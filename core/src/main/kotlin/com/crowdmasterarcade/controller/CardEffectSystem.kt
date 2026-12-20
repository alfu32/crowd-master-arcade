package com.crowdmasterarcade.controller

import com.crowdmasterarcade.config.GameConfig
import com.crowdmasterarcade.model.Age
import com.crowdmasterarcade.model.GameEvent
import com.crowdmasterarcade.model.UnitClass
import com.crowdmasterarcade.model.WeaponPerk
import com.crowdmasterarcade.model.emit
import com.crowdmasterarcade.model.AppModel
import com.crowdmasterarcade.model.AppModelFactory
import com.crowdmasterarcade.model.Card
import com.crowdmasterarcade.model.CardOperation
import com.crowdmasterarcade.model.CardTarget
import com.crowdmasterarcade.model.PlayerBrigade
import com.crowdmasterarcade.model.Road
import com.crowdmasterarcade.model.Support

object CardEffectSystem {
    private const val MAX_PER_SPECIAL_CLASS = 12
    private const val MAX_PERK_LEVEL = 3
    const val MAX_ARMY = 260
    private const val MAX_PER_SUPPORT = 4

    fun applyCard(appModel: AppModel, card: Card) {
        applyCard(appModel.player, card, appModel.runtimeConfig.maxFireRate, appModel.road.width, appModel)
    }

    fun applyCard(player: PlayerBrigade, card: Card, maxFireRate: Float, roadWidth: Float = GameConfig.ROAD_WIDTH) {
        applyCard(player, card, maxFireRate, roadWidth, appModel = null)
    }

    private fun applyCard(
        player: PlayerBrigade,
        card: Card,
        maxFireRate: Float,
        roadWidth: Float,
        appModel: AppModel?
    ) {
        val before = player.soldiers.size
        when (card.target) {
            CardTarget.MANPOWER -> applyManpower(player, card)
            CardTarget.FIREPOWER -> applyFirepower(player, card, maxFireRate)
            CardTarget.BULLET_POWER -> appModel?.let { applyBulletPower(it, card) }
            CardTarget.SOLDIER_LIFE -> applySoldierLife(player, card)
            CardTarget.BULLET_RANGE -> appModel?.let { applyBulletRange(it, card) }
            CardTarget.UNIT -> applyUnit(player, card)
            CardTarget.WEAPON -> applyWeapon(player, card)
            CardTarget.STRIKE -> appModel?.let {
                val change = card.value.toInt() * if (isGood(card)) 1 else -1
                it.strikeCharges = (it.strikeCharges + change).coerceIn(0, WarfareSystem.MAX_STRIKES)
            }
            CardTarget.MEDIC -> appModel?.let { applySupport(it, card, Support.MEDIC) }
            CardTarget.PRIEST -> appModel?.let { applySupport(it, card, Support.PRIEST) }
            CardTarget.SUPPLY -> appModel?.let { applySupport(it, card, Support.SUPPLY) }
        }
        appModel?.let { announce(it, card) }
        if (appModel != null && player.soldiers.size < before) {
            // Lost troops leave the formation in a puff, so a bad gate is felt.
            appModel.emit(GameEvent.Explosion(card.position.cpy(), 0.6f))
        }
        card.active = false
        val road = Road(roadWidth, 0f, -roadWidth / 2f, roadWidth / 2f)
        FormationSystem.recalculatePlayerFormation(player, road)
    }

    private fun applyManpower(player: PlayerBrigade, card: Card) {
        when (card.operation) {
            CardOperation.PLUS -> addSoldiers(player, card.value.toInt())
            CardOperation.MINUS -> removeSoldiers(player, card.value.toInt())
            CardOperation.TIMES -> multiplySoldiers(player, card.value.toInt())
            CardOperation.DIV -> divideSoldiers(player, card.value.toInt())
        }
    }

    private fun applyFirepower(player: PlayerBrigade, card: Card, maxFireRate: Float) {
        player.fireRate = when (card.operation) {
            CardOperation.PLUS -> player.fireRate + card.value
            CardOperation.MINUS -> player.fireRate - card.value
            CardOperation.TIMES -> player.fireRate * card.value
            CardOperation.DIV -> if (card.value <= 0f) player.fireRate else player.fireRate / card.value
        }.coerceIn(0.1f, maxFireRate)
    }

    private fun applyBulletPower(appModel: AppModel, card: Card) {
        appModel.runtimeConfig.projectileDamage = when (card.operation) {
            CardOperation.PLUS -> appModel.runtimeConfig.projectileDamage + card.value
            CardOperation.MINUS -> appModel.runtimeConfig.projectileDamage - card.value
            CardOperation.TIMES -> appModel.runtimeConfig.projectileDamage * card.value
            CardOperation.DIV -> if (card.value <= 0f) appModel.runtimeConfig.projectileDamage else appModel.runtimeConfig.projectileDamage / card.value
        }.coerceAtLeast(1f)
    }

    private fun applyBulletRange(appModel: AppModel, card: Card) {
        val currentLength = appModel.runtimeConfig.projectileLifeSeconds * appModel.runtimeConfig.projectileSpeed
        val newLength = when (card.operation) {
            CardOperation.PLUS -> currentLength + card.value
            CardOperation.MINUS -> currentLength - card.value
            CardOperation.TIMES -> currentLength * card.value
            CardOperation.DIV -> if (card.value <= 0f) currentLength else currentLength / card.value
        }.coerceAtLeast(5f)
        appModel.runtimeConfig.projectileLifeSeconds = newLength / appModel.runtimeConfig.projectileSpeed
    }

    private fun applySoldierLife(player: PlayerBrigade, card: Card) {
        val oldHealth = player.soldierHealth
        val newHealth = when (card.operation) {
            CardOperation.PLUS -> oldHealth + card.value
            CardOperation.MINUS -> oldHealth - card.value
            CardOperation.TIMES -> oldHealth * card.value
            CardOperation.DIV -> if (card.value <= 0f) oldHealth else oldHealth / card.value
        }.coerceAtLeast(1f)
        val delta = newHealth - oldHealth
        player.soldierHealth = newHealth
        player.soldiers.filter { it.alive }.forEach { soldier ->
            soldier.health = (soldier.health + delta).coerceAtLeast(1f)
        }
    }

    private fun applyUnit(player: PlayerBrigade, card: Card) {
        val unitClass = unitClassOf(card)
        val own = player.soldiers.count { it.unitClass == unitClass }
        val amount = card.value.toInt()
        val change = when (card.operation) {
            CardOperation.PLUS -> amount
            CardOperation.MINUS -> -amount
            CardOperation.TIMES -> own * amount - own
            CardOperation.DIV -> if (amount <= 0) 0 else own / amount - own
        }
        if (change > 0) {
            val room = (MAX_PER_SPECIAL_CLASS - own).coerceAtLeast(0)
            val recruits = AppModelFactory.createSoldiers(
                change.coerceAtMost(room),
                player.soldierHealth * unitClass.healthFactor
            )
            recruits.forEach {
                it.unitClass = unitClass
                it.worldPosition.set(player.position)
            }
            player.soldiers.addAll(recruits)
        } else if (change < 0) {
            var remaining = -change
            for (index in player.soldiers.indices.reversed()) {
                if (remaining == 0) break
                if (player.soldiers[index].unitClass == unitClass) {
                    player.soldiers.removeAt(index)
                    remaining -= 1
                }
            }
            if (player.soldiers.isEmpty()) player.alive = false
        }
    }

    private fun applySupport(appModel: AppModel, card: Card, support: Support) {
        val change = card.value.toInt() * if (isGood(card)) 1 else -1
        appModel.supports[support] = (appModel.support(support) + change).coerceIn(0, MAX_PER_SUPPORT)
        // Fresh ammunition shows at once.
        if (support == Support.SUPPLY && change > 0) {
            appModel.player.fireRate = (appModel.player.fireRate * 1.1f).coerceAtMost(appModel.runtimeConfig.maxFireRate)
        }
    }

    private fun applyWeapon(player: PlayerBrigade, card: Card) {
        val perk = perkOf(card)
        val level = player.perk(perk)
        val amount = card.value.toInt()
        player.perks[perk] = when (card.operation) {
            CardOperation.PLUS -> level + amount
            CardOperation.MINUS -> level - amount
            CardOperation.TIMES -> level * amount
            CardOperation.DIV -> if (amount <= 0) level else level / amount
        }.coerceIn(0, MAX_PERK_LEVEL)
    }

    fun unitClassOf(card: Card): UnitClass =
        UnitClass.entries.firstOrNull { it.name.equals(card.variant, ignoreCase = true) } ?: UnitClass.MARKSMAN

    fun perkOf(card: Card): WeaponPerk =
        WeaponPerk.entries.firstOrNull { it.name.equals(card.variant, ignoreCase = true) } ?: WeaponPerk.EXPLOSIVE

    /** The figure and caption written on a gate. */
    fun gateText(card: Card, age: Age, names: Map<UnitClass, String> = emptyMap()): Pair<String, String> {
        val value = card.value.toInt()
        val label = when (card.operation) {
            CardOperation.PLUS -> "+$value"
            CardOperation.MINUS -> "-$value"
            CardOperation.TIMES -> "x$value"
            CardOperation.DIV -> "÷$value"
        }
        val title = when (card.target) {
            CardTarget.MANPOWER -> "Troops"
            CardTarget.FIREPOWER -> "Fire rate"
            CardTarget.BULLET_POWER -> "Damage"
            CardTarget.SOLDIER_LIFE -> "Armour"
            CardTarget.BULLET_RANGE -> "Range"
            CardTarget.UNIT -> unitClassOf(card).let { names[it] ?: age.unit(it).title }
            CardTarget.STRIKE -> age.strikeName
            CardTarget.MEDIC -> age.supportName(Support.MEDIC)
            CardTarget.PRIEST -> age.supportName(Support.PRIEST)
            CardTarget.SUPPLY -> age.supportName(Support.SUPPLY)
            CardTarget.WEAPON -> perkOf(card).title
        }
        return label to title
    }

    fun isGood(card: Card): Boolean =
        card.operation == CardOperation.PLUS || card.operation == CardOperation.TIMES

    private fun announce(appModel: AppModel, card: Card) {
        val (label, title) = gateText(card, appModel.age, appModel.levelData.unitNames)
        appModel.emit(GameEvent.Gate(card.position.cpy(), label, title, isGood(card)))
    }

    fun addSoldiers(player: PlayerBrigade, count: Int) {
        val room = minOf(count, MAX_ARMY - player.soldiers.size)
        if (room <= 0) return
        player.soldiers.addAll(AppModelFactory.createSoldiers(room, player.soldierHealth))
    }

    fun removeSoldiers(player: PlayerBrigade, count: Int) {
        // Ordinary troopers leave first; recruited specialists are the last to go.
        repeat(count.coerceAtMost(player.soldiers.size).coerceAtLeast(0)) {
            val trooper = player.soldiers.indexOfLast { it.unitClass == UnitClass.TROOPER }
            player.soldiers.removeAt(if (trooper >= 0) trooper else player.soldiers.lastIndex)
        }
        if (player.soldiers.isEmpty()) player.alive = false
    }

    fun multiplySoldiers(player: PlayerBrigade, multiplier: Int) {
        val target = player.soldiers.size * multiplier.coerceAtLeast(0)
        addSoldiers(player, target - player.soldiers.size)
    }

    fun divideSoldiers(player: PlayerBrigade, divisor: Int) {
        if (divisor <= 0) return
        val target = player.soldiers.size / divisor
        removeSoldiers(player, player.soldiers.size - target)
    }
}
