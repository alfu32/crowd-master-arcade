package com.crowdmasterarcade.controller

import com.badlogic.gdx.math.Vector3
import com.crowdmasterarcade.config.GameConfig
import com.crowdmasterarcade.model.AppModel
import com.crowdmasterarcade.model.Boss
import com.crowdmasterarcade.model.BossRank
import com.crowdmasterarcade.model.Support
import com.crowdmasterarcade.model.UnitClass
import com.crowdmasterarcade.model.EnemyBrigade
import com.crowdmasterarcade.model.GameEvent
import com.crowdmasterarcade.model.Projectile
import com.crowdmasterarcade.model.WeaponPerk
import com.crowdmasterarcade.model.emit
import com.crowdmasterarcade.model.GameState
import com.crowdmasterarcade.model.RegularSoldier
import kotlin.math.floor
import kotlin.math.sqrt

object CollisionSystem {
    private const val HIT_FLASH_SECONDS = 0.12f
    private const val BOSS_HEIGHT = 4f

    fun update(appModel: AppModel) {
        handleCards(appModel)
        handleProjectiles(appModel)
        handleEnemyContact(appModel)
        handleBossContact(appModel)
        appModel.enemyBrigades.forEach { enemy ->
            enemy.soldiers.removeAll { !it.alive }
            if (enemy.soldiers.isEmpty()) enemy.alive = false
        }
    }

    private fun handleCards(appModel: AppModel) {
        passWalls(appModel)
        appModel.cards.filter { it.active && it.halfWidth <= 0f }.forEach { card ->
            if (playerFormationOverlapsCard(appModel, card.position)) {
                CardEffectSystem.applyCard(appModel, card)
            }
        }
    }

    /** A wall of gates spans the road: the side the column is on is taken and the rest vanish. */
    private fun passWalls(appModel: AppModel) {
        val walls = appModel.cards.filter { it.active && it.halfWidth > 0f && it.position.z <= 1f }
        if (walls.isEmpty()) return
        val x = appModel.player.position.x
        val first = walls.minOf { it.position.z }
        val row = appModel.cards.filter { it.active && it.halfWidth > 0f && it.position.z - first < 0.5f }
        val chosen = row.minByOrNull { kotlin.math.abs(it.position.x - x) } ?: return
        CardEffectSystem.applyCard(appModel, chosen)
        row.forEach { it.active = false }
    }

    private fun playerFormationOverlapsCard(appModel: AppModel, cardPosition: Vector3): Boolean {
        val aliveSoldiers = appModel.player.soldiers.asSequence().filter { it.alive && it.unitClass != UnitClass.AIR }
        return aliveSoldiers.any { soldier ->
            overlaps(soldier.worldPosition, cardPosition, GameConfig.CARD_COLLISION_RADIUS)
        }
    }

    /** Living enemy soldiers bucketed by ground cell, so a hit test looks only at neighbours. */
    private class Target(val brigade: EnemyBrigade, val soldier: RegularSoldier)

    private const val CELL = 1.5f
    /** Nothing the column fires reaches further than this. */
    private const val HIT_DEPTH = 140f

    private fun cellKey(x: Int, z: Int): Long = (x.toLong() shl 32) xor (z.toLong() and 0xFFFFFFFFL)

    private fun grid(appModel: AppModel): Map<Long, MutableList<Target>> {
        val grid = HashMap<Long, MutableList<Target>>()
        appModel.enemyBrigades.forEach { enemy ->
            if (!enemy.alive) return@forEach
            enemy.soldiers.forEach { soldier ->
                if (soldier.alive && soldier.worldPosition.z < HIT_DEPTH) {
                    val key = cellKey(floor(soldier.worldPosition.x / CELL).toInt(), floor(soldier.worldPosition.z / CELL).toInt())
                    grid.getOrPut(key) { mutableListOf() } += Target(enemy, soldier)
                }
            }
        }
        return grid
    }

    private inline fun forNear(grid: Map<Long, List<Target>>, x: Float, z: Float, radius: Float, action: (Target) -> Unit) {
        for (cx in floor((x - radius) / CELL).toInt()..floor((x + radius) / CELL).toInt()) {
            for (cz in floor((z - radius) / CELL).toInt()..floor((z + radius) / CELL).toInt()) {
                grid[cellKey(cx, cz)]?.forEach(action)
            }
        }
    }

    private fun handleProjectiles(appModel: AppModel) {
        val grid = grid(appModel)
        appModel.projectiles.forEach { projectile ->
            if (!projectile.active) return@forEach
            var hit: Target? = null
            var best = Float.MAX_VALUE
            val position = projectile.position
            // Aircraft strafe strongpoints; the ground troops' fire cannot reach them.
            if (projectile.unitClass == UnitClass.AIR) {
                val post = appModel.emplacements.firstOrNull {
                    it.alive && kotlin.math.abs(position.x - it.position.x) < 1.4f && kotlin.math.abs(position.z - it.position.z) < 1.4f
                }
                if (post != null) {
                    WarfareSystem.damage(appModel, post, 0.12f)
                    appModel.emit(GameEvent.Explosion(position.cpy(), 0.8f))
                    projectile.active = false
                    return@forEach
                }
            }
            forNear(grid, position.x, position.z, GameConfig.PROJECTILE_COLLISION_RADIUS) { target ->
                val soldier = target.soldier
                if (soldier.alive && soldier.id !in projectile.hitIds) {
                    val distance = position.dst2(soldier.worldPosition)
                    if (distance <= GameConfig.PROJECTILE_COLLISION_RADIUS * GameConfig.PROJECTILE_COLLISION_RADIUS && distance < best) {
                        best = distance
                        hit = target
                    }
                }
            }
            val target = hit
            if (target != null) {
                if (projectile.splashRadius > 0f) {
                    explode(appModel, projectile, grid)
                    projectile.active = false
                } else {
                    damageSoldier(appModel, target, projectile.damage, projectile.velocity.x * 0.05f, 2.5f)
                    appModel.emit(GameEvent.Impact(position.cpy()))
                    projectile.hitIds += target.soldier.id
                    if (projectile.pierce > 0) projectile.pierce -= 1 else projectile.active = false
                }
                return@forEach
            }
            val boss = appModel.bosses.firstOrNull { boss ->
                boss.active && boss.alive && position.y < BOSS_HEIGHT &&
                    overlapsBossFootprint(position, boss, GameConfig.PROJECTILE_COLLISION_RADIUS)
            } ?: return@forEach
            if (projectile.splashRadius > 0f) {
                explode(appModel, projectile, grid)
            } else {
                damageBoss(appModel, boss, projectile.damage)
                appModel.emit(GameEvent.Impact(position.cpy()))
            }
            projectile.active = false
        }
    }

    /** A blast at the projectile: full damage to everything inside its radius, with a shove. */
    fun explode(appModel: AppModel, projectile: Projectile) = explode(appModel, projectile, grid(appModel))

    private fun explode(appModel: AppModel, projectile: Projectile, grid: Map<Long, List<Target>>) {
        val at = projectile.position
        val radius = projectile.splashRadius.coerceAtLeast(0.5f)
        appModel.emit(GameEvent.Explosion(at.cpy(), radius))
        forNear(grid, at.x, at.z, radius) { target ->
            val soldier = target.soldier
            val dx = soldier.worldPosition.x - at.x
            val dz = soldier.worldPosition.z - at.z
            val distance = sqrt(dx * dx + dz * dz)
            if (soldier.alive && distance <= radius) {
                val push = (1f - distance / radius) * 6f / distance.coerceAtLeast(0.2f)
                soldier.knockX += dx * push
                soldier.knockZ += dz * push
                damageSoldier(appModel, target, projectile.damage, dx * push, dz * push)
            }
        }
        appModel.bosses.forEach { boss ->
            if (boss.active && boss.alive && overlapsBossFootprint(at, boss, radius * 0.5f)) {
                damageBoss(appModel, boss, projectile.damage)
            }
        }
    }

    private fun damageSoldier(appModel: AppModel, target: Target, damage: Float, pushX: Float, pushZ: Float) {
        val soldier = target.soldier
        appModel.scoreData.levelPoints += minOf(damage, soldier.health.coerceAtLeast(0f))
        soldier.health -= damage
        soldier.hitFlash = HIT_FLASH_SECONDS
        if (soldier.health <= 0f) {
            soldier.alive = false
            appModel.emit(
                GameEvent.Death(
                    soldier.worldPosition.cpy(),
                    target.brigade.unit?.let(appModel.age::modelKey) ?: target.brigade.modelPath,
                    target.brigade.color,
                    false,
                    Vector3(pushX, 3.5f, pushZ)
                )
            )
        }
    }

    fun damageBoss(appModel: AppModel, boss: Boss, damage: Float) {
        appModel.scoreData.levelPoints += minOf(damage, boss.health.coerceAtLeast(0f))
        boss.health -= damage
        boss.hitFlash = HIT_FLASH_SECONDS
        val wasAlive = boss.alive
        boss.alive = boss.health > 0f
        if (wasAlive && !boss.alive) {
            appModel.emit(GameEvent.BossDown(boss.position.cpy(), boss.hitHalfWidth, boss.rank))
            if (boss.rank == BossRank.ULTRA && appModel.bosses.none { it.alive }) rout(appModel)
        }
    }

    /** With the last commander gone the whole host is blown away. */
    private fun rout(appModel: AppModel) {
        appModel.enemyBrigades.filter { it.alive }.forEach { brigade ->
            brigade.soldiers.forEach { soldier ->
                if (soldier.alive && soldier.worldPosition.z < 60f) {
                    val away = soldier.worldPosition.x * 0.8f
                    appModel.emit(
                        GameEvent.Death(
                            soldier.worldPosition.cpy(), brigade.unit?.let(appModel.age::modelKey) ?: brigade.modelPath,
                            brigade.color, false, Vector3(away, 4f + soldier.id % 5, 3f)
                        )
                    )
                }
                soldier.alive = false
            }
        }
        appModel.emplacements.forEach { WarfareSystem.damage(appModel, it, it.health) }
        appModel.incoming.clear()
    }

    private fun handleEnemyContact(appModel: AppModel) {
        var playerDeaths = false
        // A shield wall softens every blow received.
        val guard = WarfareSystem.guard(appModel)
        val morale = 1f + 0.12f * appModel.support(Support.PRIEST)
        appModel.enemyBrigades.filter { it.alive }.forEach { enemy ->
            val contactPairs = contactPairs(appModel.player.soldiers.filter { it.unitClass != UnitClass.AIR }, enemy.soldiers)
            if (contactPairs.isNotEmpty()) {
                contactPairs.forEach { (playerSoldier, enemySoldier) ->
                    playerSoldier.health -= enemy.unitStrength / guard
                    enemySoldier.health -= appModel.player.soldierHealth * playerSoldier.unitClass.damageFactor * morale
                    if (playerSoldier.health <= 0f && playerSoldier.alive) {
                        playerSoldier.alive = false
                        playerDeaths = true
                        if (playerSoldier.unitClass == UnitClass.TROOPER) appModel.fallen += 1
                        appModel.emit(
                            GameEvent.Death(
                                playerSoldier.worldPosition.cpy(),
                                appModel.unitKey(playerSoldier.unitClass),
                                appModel.player.color,
                                true,
                                Vector3(0f, 3f, -2.5f)
                            )
                        )
                    }
                    if (enemySoldier.health <= 0f) {
                        enemySoldier.alive = false
                        appModel.emit(
                            GameEvent.Death(
                                enemySoldier.worldPosition.cpy(), enemy.unit?.let(appModel.age::modelKey) ?: enemy.modelPath,
                                enemy.color, false, Vector3(0f, 3f, 2.5f)
                            )
                        )
                    }
                }
                enemy.soldiers.removeAll { !it.alive }
                if (enemy.soldiers.isEmpty()) enemy.alive = false
            }
        }
        if (playerDeaths) {
            appModel.player.soldiers.removeAll { !it.alive }
            FormationSystem.recalculatePlayerFormation(appModel.player, appModel.road)
        }
    }

    private fun handleBossContact(appModel: AppModel) {
        appModel.bosses.filter { it.active && it.alive }.forEach { boss ->
            if (!overlapsBossFootprint(appModel.player.position, boss, GameConfig.PLAYER_COLLISION_RADIUS)) return@forEach
            if (boss.rank == BossRank.MINI) {
                // A lieutenant that breaks through takes a third of the column with it.
                val lost = maxOf(8, appModel.player.soldiers.size * 3 / 10)
                appModel.fallen += minOf(lost, appModel.player.soldiers.size)
                CardEffectSystem.removeSoldiers(appModel.player, lost)
                FormationSystem.recalculatePlayerFormation(appModel.player, appModel.road)
                damageBoss(appModel, boss, boss.health)
                appModel.emit(GameEvent.Explosion(appModel.player.position.cpy(), 2.5f))
            } else {
                appModel.player.soldiers.clear()
                appModel.player.alive = false
                appModel.gameState = GameState.LOST
            }
        }
    }

    fun overlaps(a: Vector3, b: Vector3, radius: Float): Boolean = a.dst2(b) <= radius * radius

    private fun contactPairs(
        playerSoldiers: List<RegularSoldier>,
        enemySoldiers: List<RegularSoldier>
    ): List<Pair<RegularSoldier, RegularSoldier>> {
        val alivePlayers = playerSoldiers.filter { it.alive }
        val aliveEnemies = enemySoldiers.filter { it.alive }
        if (alivePlayers.isEmpty() || aliveEnemies.isEmpty()) return emptyList()
        val padding = GameConfig.SOLDIER_SPACING * 0.75f
        if (!boundsOverlap(alivePlayers, aliveEnemies, padding)) return emptyList()
        val radius = GameConfig.SOLDIER_SPACING * 0.72f
        val pairs = mutableListOf<Pair<RegularSoldier, RegularSoldier>>()
        val matchedEnemies = mutableSetOf<Long>()
        alivePlayers.forEach { player ->
            val enemy = aliveEnemies.firstOrNull { enemy ->
                enemy.id !in matchedEnemies && overlaps(player.worldPosition, enemy.worldPosition, radius)
            }
            if (enemy != null) {
                matchedEnemies += enemy.id
                pairs += player to enemy
            }
        }
        return pairs
    }

    private fun boundsOverlap(
        first: List<RegularSoldier>,
        second: List<RegularSoldier>,
        padding: Float
    ): Boolean {
        val firstMinX = first.minOf { it.worldPosition.x } - padding
        val firstMaxX = first.maxOf { it.worldPosition.x } + padding
        val firstMinZ = first.minOf { it.worldPosition.z } - padding
        val firstMaxZ = first.maxOf { it.worldPosition.z } + padding
        val secondMinX = second.minOf { it.worldPosition.x } - padding
        val secondMaxX = second.maxOf { it.worldPosition.x } + padding
        val secondMinZ = second.minOf { it.worldPosition.z } - padding
        val secondMaxZ = second.maxOf { it.worldPosition.z } + padding
        return firstMinX <= secondMaxX &&
            firstMaxX >= secondMinX &&
            firstMinZ <= secondMaxZ &&
            firstMaxZ >= secondMinZ
    }

    private fun overlapsBossFootprint(point: Vector3, boss: Boss, padding: Float): Boolean =
        point.x >= boss.position.x - boss.hitHalfWidth - padding &&
            point.x <= boss.position.x + boss.hitHalfWidth + padding &&
            point.z >= boss.position.z - boss.hitHalfDepth - padding &&
            point.z <= boss.position.z + boss.hitHalfDepth + padding
}
