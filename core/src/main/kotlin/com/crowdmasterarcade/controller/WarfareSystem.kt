package com.crowdmasterarcade.controller

import com.badlogic.gdx.math.Vector3
import com.crowdmasterarcade.config.GameConfig
import com.crowdmasterarcade.model.AppModel
import com.crowdmasterarcade.model.AppModelFactory
import com.crowdmasterarcade.model.BossRank
import com.crowdmasterarcade.model.Emplacement
import com.crowdmasterarcade.model.EmplacementKind
import com.crowdmasterarcade.model.EnemyShell
import com.crowdmasterarcade.model.GameEvent
import com.crowdmasterarcade.model.InputState
import com.crowdmasterarcade.model.RegularSoldier
import com.crowdmasterarcade.model.Strike
import com.crowdmasterarcade.model.Support
import com.crowdmasterarcade.model.UnitClass
import com.crowdmasterarcade.model.WeaponPerk
import com.crowdmasterarcade.model.emit

/** Strongpoints that fire on the column, the support it calls in, and the helpers that march with it. */
object WarfareSystem {
    const val MAX_STRIKES = 5
    const val FIRE_RANGE = 24f
    const val STRIKE_NEAR = 1f
    const val STRIKE_FAR = 36f
    private const val SHELL_SECONDS = 1.1f
    private const val SHELL_RADIUS = 1.7f
    private const val STRIKE_DELAY = 1.1f
    private const val HEAL_SECONDS = 2.5f
    private const val SUPPLY_SECONDS = 22f

    fun update(appModel: AppModel, input: InputState, deltaTime: Float) {
        if (input.strike) {
            input.strike = false
            callStrike(appModel)
        }
        val due = appModel.strikes.filter { strike -> strike.countdown -= deltaTime; strike.countdown <= 0f }
        appModel.strikes.removeAll(due)
        due.forEach { _ -> land(appModel) }
        fireEmplacements(appModel, deltaTime)
        fireStructures(appModel, deltaTime)
        landShells(appModel, deltaTime)
        support(appModel, deltaTime)
    }

    fun callStrike(appModel: AppModel): Boolean {
        if (appModel.strikeCharges <= 0 || appModel.strikes.isNotEmpty()) return false
        appModel.strikeCharges -= 1
        appModel.strikes += Strike(STRIKE_DELAY)
        appModel.emit(GameEvent.StrikeCalled(appModel.age.strikeName))
        appModel.emit(GameEvent.FlyOver(appModel.player.position.x))
        return true
    }

    fun inStrikeWindow(z: Float): Boolean = z in STRIKE_NEAR..STRIKE_FAR

    private fun land(appModel: AppModel) {
        // Standing air defences draw the strike onto themselves; the rest of the field is spared.
        val guard = appModel.emplacements
            .filter { it.alive && it.kind == EmplacementKind.AIR_DEFENCE && inStrikeWindow(it.position.z) }
            .minByOrNull { it.position.z }
        if (guard != null) {
            appModel.emit(GameEvent.Explosion(guard.position.cpy().add(0f, 1f, 0f), 3f))
            appModel.emit(GameEvent.Notice(guard.position.cpy().add(0f, 3f, 0f), "Air defence!"))
            damage(appModel, guard, 1f)
            return
        }
        var z = 6f
        var side = 1f
        while (z < STRIKE_FAR) {
            appModel.emit(GameEvent.Explosion(Vector3(side * 2.8f, 0.5f, z), 3.2f))
            side = -side
            z += 6f
        }
        appModel.emplacements.forEach { if (it.alive && inStrikeWindow(it.position.z)) damage(appModel, it, 1f) }
        appModel.enemyBrigades.forEach { brigade ->
            if (!brigade.alive) return@forEach
            brigade.soldiers.forEach { soldier ->
                // Most of those caught in the open fall.
                if (soldier.alive && inStrikeWindow(soldier.worldPosition.z) && soldier.id % 4L != 0L) {
                    soldier.alive = false
                    appModel.scoreData.levelPoints += soldier.health.coerceAtLeast(0f)
                    appModel.emit(
                        GameEvent.Death(
                            soldier.worldPosition.cpy(), brigade.unit?.let(appModel.age::modelKey) ?: brigade.modelPath,
                            brigade.color, false, Vector3((soldier.id % 5 - 2) * 1.2f, 6f, 2f)
                        )
                    )
                }
            }
        }
        appModel.bosses.forEach { boss ->
            if (boss.active && boss.alive && inStrikeWindow(boss.position.z)) {
                val share = when (boss.rank) {
                    BossRank.MINI -> 0.5f
                    BossRank.BIG -> 0.2f
                    BossRank.ULTRA -> 0.08f
                }
                CollisionSystem.damageBoss(appModel, boss, boss.maxHealth * share)
            }
        }
    }

    fun damage(appModel: AppModel, emplacement: Emplacement, amount: Float) {
        if (!emplacement.alive) return
        emplacement.health -= amount
        emplacement.hitFlash = 0.15f
        if (emplacement.health <= 0.001f) {
            emplacement.alive = false
            appModel.scoreData.levelPoints += emplacement.power * 40f
            appModel.emit(GameEvent.Fallen(emplacement.position.cpy(), emplacement.kind))
        }
    }

    /** What the priests' blessing and the shield wall take off every blow received. */
    fun guard(appModel: AppModel): Float =
        1f + 0.5f * appModel.player.perk(WeaponPerk.SHIELD) + 0.25f * appModel.support(Support.PRIEST)

    private fun fireEmplacements(appModel: AppModel, deltaTime: Float) {
        appModel.emplacements.forEach { post ->
            post.hitFlash = (post.hitFlash - deltaTime).coerceAtLeast(0f)
            if (!post.alive || post.position.z > FIRE_RANGE || post.position.z < -2f) return@forEach
            post.cooldown -= deltaTime
            if (post.cooldown > 0f) return@forEach
            if (post.kind == EmplacementKind.AIR_DEFENCE) {
                val flyer = appModel.player.soldiers.firstOrNull { it.alive && it.unitClass == UnitClass.AIR } ?: return@forEach
                post.cooldown = 1.2f
                appModel.emit(GameEvent.EnemyFire(post.position.cpy().add(0f, 1.2f, 0f)))
                appModel.emit(GameEvent.Explosion(flyer.worldPosition.cpy().add(0f, 2.4f, 0f), 0.7f))
                wound(appModel, flyer, post.power * 2.5f / guard(appModel))
                return@forEach
            }
            post.cooldown = if (post.kind == EmplacementKind.REDOUBT) 1.7f else 2.4f
            val from = post.position.cpy().add(0f, 3f, 0f)
            val target = Vector3(appModel.player.position.x, 0.3f, 1.2f)
            appModel.incoming += EnemyShell(from, target, post.power, SHELL_SECONDS)
            appModel.emit(GameEvent.EnemyFire(from))
        }
    }

    /** Buildings barring the road shoot like the strongpoints beside it, the bigger the harder. */
    private fun fireStructures(appModel: AppModel, deltaTime: Float) {
        appModel.bosses.forEach { boss ->
            if (boss.structure == null || !boss.active || !boss.alive) return@forEach
            if (boss.position.z > FIRE_RANGE || boss.position.z < boss.hitHalfDepth) return@forEach
            boss.cooldown -= deltaTime
            if (boss.cooldown > 0f) return@forEach
            val (pause, power) = when (boss.rank) {
                BossRank.MINI -> 2.6f to 10f
                BossRank.BIG -> 2.1f to 14f
                BossRank.ULTRA -> 1.6f to 18f
            }
            boss.cooldown = pause
            val from = boss.position.cpy().add(0f, 3f, 0f)
            val target = Vector3(appModel.player.position.x, 0.3f, 1.2f)
            appModel.incoming += EnemyShell(from, target, power, SHELL_SECONDS)
            appModel.emit(GameEvent.EnemyFire(from))
        }
    }

    private fun landShells(appModel: AppModel, deltaTime: Float) {
        val landed = appModel.incoming.filter { shell -> shell.elapsed += deltaTime; shell.elapsed >= shell.duration }
        if (landed.isEmpty()) return
        appModel.incoming.removeAll(landed)
        landed.forEach { shell ->
            appModel.emit(GameEvent.Explosion(shell.target.cpy(), 1.3f))
            // Heavier guns catch more of the column.
            val caught = (shell.power / 2.5f).toInt().coerceIn(3, 10)
            appModel.player.soldiers
                .filter { it.alive && it.unitClass != UnitClass.AIR && near(it, shell.target) }
                .sortedBy { it.worldPosition.dst2(shell.target) }
                .take(caught)
                .forEach { wound(appModel, it, shell.power / guard(appModel)) }
        }
        bury(appModel)
    }

    private fun near(soldier: RegularSoldier, at: Vector3): Boolean {
        val dx = soldier.worldPosition.x - at.x
        val dz = soldier.worldPosition.z - at.z
        return dx * dx + dz * dz <= SHELL_RADIUS * SHELL_RADIUS
    }

    private fun wound(appModel: AppModel, soldier: RegularSoldier, damage: Float) {
        soldier.health -= damage
        soldier.hitFlash = 0.12f
        if (soldier.health <= 0f && soldier.alive) {
            soldier.alive = false
            if (soldier.unitClass == UnitClass.TROOPER) appModel.fallen += 1
            appModel.emit(
                GameEvent.Death(
                    soldier.worldPosition.cpy(), appModel.unitKey(soldier.unitClass),
                    appModel.player.color, true, Vector3((soldier.id % 5 - 2) * 1.1f, 5f, -2f)
                )
            )
        }
    }

    private fun bury(appModel: AppModel) {
        if (appModel.player.soldiers.removeAll { !it.alive }) {
            if (appModel.player.soldiers.isEmpty()) appModel.player.alive = false
            FormationSystem.recalculatePlayerFormation(appModel.player, appModel.road)
        }
    }

    private fun support(appModel: AppModel, deltaTime: Float) {
        bury(appModel)
        val medics = appModel.support(Support.MEDIC)
        val supplies = appModel.support(Support.SUPPLY)
        if (medics + supplies == 0) return
        val before = appModel.supportClock
        appModel.supportClock += deltaTime
        fun due(every: Float) = (appModel.supportClock / every).toInt() > (before / every).toInt()

        if (medics > 0 && appModel.fallen > 0 && due(HEAL_SECONDS)) {
            val revived = minOf(appModel.fallen, medics * 3)
            appModel.fallen -= revived
            val recruits = AppModelFactory.createSoldiers(revived, appModel.player.soldierHealth)
            recruits.forEach { it.worldPosition.set(appModel.player.position) }
            appModel.player.soldiers.addAll(recruits)
            FormationSystem.recalculatePlayerFormation(appModel.player, appModel.road)
            appModel.emit(GameEvent.Healed(appModel.player.position.cpy().add(0f, 0f, GameConfig.PLAYER_Z + 1f)))
        }
        if (supplies > 0 && due(SUPPLY_SECONDS / supplies) && appModel.strikeCharges < MAX_STRIKES) {
            appModel.strikeCharges += 1
            appModel.emit(GameEvent.Notice(appModel.player.position.cpy().add(0f, 2.4f, 0f), "+1 ${appModel.age.strikeName}"))
        }
    }
}
