package com.crowdmasterarcade

import com.badlogic.gdx.math.Vector3
import com.crowdmasterarcade.controller.CardEffectSystem
import com.crowdmasterarcade.controller.CollisionSystem
import com.crowdmasterarcade.model.AppModelFactory
import com.crowdmasterarcade.model.Card
import com.crowdmasterarcade.model.CardOperation
import com.crowdmasterarcade.model.CardTarget
import com.crowdmasterarcade.model.DefaultLevels
import com.crowdmasterarcade.model.GameEvent
import com.crowdmasterarcade.model.LevelTextParser
import com.crowdmasterarcade.model.LevelTextWriter
import com.crowdmasterarcade.model.UnitClass
import com.crowdmasterarcade.model.WeaponPerk
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GateTest {
    private fun gate(target: CardTarget, value: Float, variant: String, op: CardOperation = CardOperation.PLUS) =
        Card(9000L, op, target, value, "", Vector3(), 0f, true, variant)

    @Test
    fun unitGateRecruitsSpecialistsWhoOutliveOrdinaryTroopers() {
        val model = AppModelFactory.initAppModel()
        CardEffectSystem.applyCard(model, gate(CardTarget.UNIT, 2f, "siege"))
        val siege = model.player.soldiers.filter { it.unitClass == UnitClass.SIEGE }
        assertEquals(2, siege.size)
        assertEquals(model.player.soldierHealth * UnitClass.SIEGE.healthFactor, siege.first().health)

        CardEffectSystem.removeSoldiers(model.player, model.player.soldiers.size - 2)
        assertTrue(model.player.soldiers.all { it.unitClass == UnitClass.SIEGE })
    }

    @Test
    fun weaponGateRaisesAPerkUpToItsLimit() {
        val model = AppModelFactory.initAppModel()
        repeat(5) { CardEffectSystem.applyCard(model, gate(CardTarget.WEAPON, 1f, "pierce")) }
        assertEquals(3, model.player.perk(WeaponPerk.PIERCE))
    }

    @Test
    fun explosiveShotDamagesNeighboursAndReportsTheBlast() {
        val model = AppModelFactory.initAppModel()
        model.cards.clear()
        val enemy = model.enemyBrigades.first()
        val first = enemy.soldiers[0]
        val second = enemy.soldiers[1]
        val projectile = model.projectiles.first()
        projectile.position.set(first.worldPosition)
        projectile.damage = 100f
        projectile.splashRadius = 3f
        projectile.active = true

        CollisionSystem.update(model)

        assertTrue(!first.alive && !second.alive)
        assertTrue(model.events.any { it is GameEvent.Explosion })
    }

    @Test
    fun newLevelFieldsSurviveWritingAndReading() {
        val level = LevelTextParser.parse(
            DefaultLevels.ravenBendText.replaceFirst(
                "name:",
                "age: medieval\nseason: winter\ncampaign: Test\nunlocked: true\nname:"
            ).replaceFirst("cards:", "cards:\n  - op: plus, param: unit, val: 2, x: 0, z: 10, unit: champion\n  - op: plus, param: weapon, val: 1, x: 0, z: 20, weapon: shield")
        )
        val again = LevelTextParser.parse(LevelTextWriter.write(level))
        assertEquals(level.cards, again.cards)
        assertEquals(level.age, again.age)
        assertEquals(level.season, again.season)
        assertEquals(level.campaign, again.campaign)
        assertEquals(level.unlocked, again.unlocked)
    }
}
