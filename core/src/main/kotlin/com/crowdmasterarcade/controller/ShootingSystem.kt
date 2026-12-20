package com.crowdmasterarcade.controller

import com.crowdmasterarcade.config.GameConfig
import com.crowdmasterarcade.model.AppModel
import com.crowdmasterarcade.model.EmplacementKind
import com.crowdmasterarcade.model.EnemyBrigade
import com.crowdmasterarcade.model.GameEvent
import com.crowdmasterarcade.model.Projectile
import com.crowdmasterarcade.model.RegularSoldier
import com.crowdmasterarcade.model.UnitClass
import com.crowdmasterarcade.model.WeaponPerk
import com.crowdmasterarcade.model.emit
import kotlin.math.max

object ShootingSystem {
    private const val SIEGE_GRAVITY = 16f
    const val AIR_HEIGHT = 2.6f

    fun update(appModel: AppModel, deltaTime: Float) {
        val player = appModel.player
        player.fireCooldown -= deltaTime
        player.soldiers.forEach { if (it.unitClass != UnitClass.TROOPER) it.cooldown -= deltaTime }
        if (!player.alive || player.soldiers.isEmpty()) return
        if (!hasTargetAhead(appModel)) return

        // One scan position through the pool for the whole volley.
        var next = 0
        fun free(): Projectile? {
            while (next < appModel.projectiles.size) {
                val projectile = appModel.projectiles[next++]
                if (!projectile.active) return projectile
            }
            return null
        }

        // Specialists shoot first, so a full pool never silences them.
        player.soldiers.forEach { soldier ->
            if (soldier.alive && soldier.unitClass != UnitClass.TROOPER && soldier.cooldown <= 0f) {
                val projectile = free() ?: return@forEach
                fire(appModel, soldier, projectile, 0f)
                soldier.cooldown = 1f / (player.fireRate * soldier.unitClass.rateFactor).coerceIn(0.1f, 12f)
                appModel.emit(GameEvent.Shot(projectile.position.cpy(), soldier.unitClass))
            }
        }

        if (player.fireCooldown > 0f) return
        var fired = false
        var flashes = 0
        val extra = player.perk(WeaponPerk.MULTISHOT)
        player.volley += 1
        player.soldiers.forEachIndexed { index, soldier ->
            if (!soldier.alive || soldier.unitClass != UnitClass.TROOPER) return@forEachIndexed
            val projectile = free() ?: return@forEachIndexed
            fire(appModel, soldier, projectile, 0f)
            fired = true
            if ((index + player.volley) % 7 == 0 && flashes++ < 12) {
                appModel.emit(GameEvent.Shot(projectile.position.cpy(), UnitClass.TROOPER))
            }
            if (extra > 0 && index % 3 == 0) {
                for (side in 1..extra) {
                    val spread = free() ?: break
                    fire(appModel, soldier, spread, (if (side % 2 == 0) -1f else 1f) * (side + 1) / 2 * 2.2f)
                }
            }
        }

        if (!fired) return
        player.fireCooldown = 1f / player.fireRate.coerceAtLeast(0.1f)
    }

    private fun fire(appModel: AppModel, soldier: RegularSoldier, projectile: Projectile, sideways: Float) {
        val player = appModel.player
        val unitClass = soldier.unitClass
        val speed = appModel.runtimeConfig.projectileSpeed
        val life = appModel.runtimeConfig.projectileLifeSeconds * unitClass.rangeFactor
        projectile.position.set(soldier.worldPosition).add(0f, 0.45f, 0.35f)
        projectile.velocity.set(sideways, 0f, speed)
        projectile.damage = appModel.runtimeConfig.projectileDamage * unitClass.damageFactor
        projectile.remainingLife = life
        projectile.active = true
        projectile.unitClass = unitClass
        projectile.style = appModel.age.projectile
        projectile.hitIds.clear()
        projectile.pierce = unitClass.pierce + player.perk(WeaponPerk.PIERCE)
        val explosive = player.perk(WeaponPerk.EXPLOSIVE)
        val explosiveRound = unitClass == UnitClass.TROOPER && explosive > 0 && soldier.id % 4L == player.volley % 4L
        projectile.splashRadius = max(unitClass.splashRadius, if (explosiveRound) 0.8f + 0.3f * explosive else 0f)
        projectile.gravity = 0f
        if (unitClass == UnitClass.AIR) {
            projectile.position.y += AIR_HEIGHT
            // Dive on a strongpoint if one is within reach, air defences first.
            val post = appModel.emplacements
                .filter { it.alive && it.position.z > 3f && it.position.z < speed * life }
                .minByOrNull { (if (it.kind == EmplacementKind.AIR_DEFENCE) 0f else 100f) + it.position.z }
            val aimZ = post?.position?.z ?: nearestTargetZ(appModel).coerceIn(6f, 30f)
            val aimX = post?.position?.x ?: projectile.position.x
            projectile.velocity.set(aimX - projectile.position.x, 0.6f - projectile.position.y, aimZ - projectile.position.z)
                .nor().scl(speed)
        }
        if (unitClass == UnitClass.SIEGE) {
            // Lob the shell so that it lands on the nearest foe ahead.
            val distance = (nearestTargetZ(appModel) - projectile.position.z).coerceIn(4f, speed * life)
            val flight = distance / (speed * 0.6f)
            projectile.velocity.z = speed * 0.6f
            projectile.gravity = SIEGE_GRAVITY
            projectile.velocity.y = SIEGE_GRAVITY * flight * 0.5f - (projectile.position.y - GameConfig.PLAYER_Y) / flight
            projectile.remainingLife = flight + 0.5f
        }
    }

    private fun nearestTargetZ(appModel: AppModel): Float {
        var nearest = Float.MAX_VALUE
        appModel.enemyBrigades.forEach { enemy ->
            if (enemy.alive) {
                enemy.soldiers.firstOrNull { it.alive && it.worldPosition.z > GameConfig.PLAYER_Z + 1f }
                    ?.let { nearest = minOf(nearest, it.worldPosition.z) }
            }
        }
        appModel.bosses.forEach { boss ->
            if (boss.active && boss.alive && boss.position.z > GameConfig.PLAYER_Z) nearest = minOf(nearest, boss.position.z)
        }
        return nearest
    }

    fun updateProjectiles(appModel: AppModel, deltaTime: Float) {
        appModel.projectiles.forEach { projectile ->
            if (!projectile.active) return@forEach
            projectile.remainingLife -= deltaTime
            if (projectile.gravity > 0f) projectile.velocity.y -= projectile.gravity * deltaTime
            projectile.position.mulAdd(projectile.velocity, deltaTime)
            val landed = projectile.gravity > 0f && projectile.velocity.y < 0f && projectile.position.y <= GameConfig.PLAYER_Y
            if (landed) {
                CollisionSystem.explode(appModel, projectile)
                projectile.active = false
            } else if (projectile.remainingLife <= 0f || projectile.position.z > appModel.road.length || projectile.position.z < -10f) {
                projectile.active = false
            }
        }
    }

    private fun hasTargetAhead(appModel: AppModel): Boolean {
        appModel.enemyBrigades.filter { it.alive }.forEach { enemy: EnemyBrigade ->
            enemy.soldiers.firstOrNull { it.alive }?.let { soldier ->
                if (soldier.worldPosition.z > GameConfig.PLAYER_Z) return true
            }
        }
        appModel.bosses.filter { it.active && it.alive }.forEach { boss ->
            if (boss.position.z > GameConfig.PLAYER_Z) return true
        }
        if (appModel.player.soldiers.any { it.unitClass == UnitClass.AIR }) {
            return appModel.emplacements.any { it.alive && it.position.z > 3f && it.position.z < 30f }
        }
        return false
    }
}
