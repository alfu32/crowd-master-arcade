package com.crowdmasterarcade.controller

import com.badlogic.gdx.math.Vector3
import com.crowdmasterarcade.config.GameConfig
import com.crowdmasterarcade.model.EnemyBrigade
import com.crowdmasterarcade.model.PlayerBrigade
import com.crowdmasterarcade.model.RegularSoldier
import com.crowdmasterarcade.model.Road
import com.crowdmasterarcade.model.UnitClass
import kotlin.math.ceil
import kotlin.math.min

object FormationSystem {
    private const val SPECIAL_SPACING = 1.25f

    fun recalculateFormation(
        soldiers: MutableList<RegularSoldier>,
        roadWidth: Float = GameConfig.ROAD_WIDTH,
        zDirection: Float = -1f,
        spacing: Float = GameConfig.SOLDIER_SPACING
    ) {
        val count = soldiers.size
        if (count == 0) return
        val unitSpacing = spacing.coerceAtLeast(GameConfig.SOLDIER_SPACING)
        val usableWidth = (roadWidth - unitSpacing).coerceAtLeast(unitSpacing)
        val columns = ceil(usableWidth / unitSpacing).toInt().coerceAtLeast(1)
        soldiers.forEachIndexed { index, soldier ->
            val row = index / columns
            val column = index % columns
            val rowWidth = minOf(columns, count - row * columns)
            val x = (column - (rowWidth - 1) / 2f) * unitSpacing
            val z = row * unitSpacing * zDirection
            soldier.localOffset.set(x, 0f, z)
        }
    }

    fun recalculatePlayerFormation(player: PlayerBrigade, road: Road) {
        val width = playerFormationWidth(player.position.x, road, player.formationSpacing)
        val specials = player.soldiers.filter { it.unitClass != UnitClass.TROOPER }
        if (specials.isEmpty()) {
            recalculateFormation(player.soldiers, width, zDirection = 1f, spacing = player.formationSpacing)
            return
        }
        recalculateFormation(
            player.soldiers.filterTo(mutableListOf()) { it.unitClass == UnitClass.TROOPER },
            width,
            zDirection = 1f,
            spacing = player.formationSpacing
        )
        // Specialists are larger and ride behind the troopers, in wider rows.
        val spacing = SPECIAL_SPACING
        val columns = (maxFormationWidthAt(player.position.x, road, spacing) / spacing).toInt().coerceIn(1, 4)
        specials.forEachIndexed { index, soldier ->
            val row = index / columns
            val rowWidth = minOf(columns, specials.size - row * columns)
            soldier.localOffset.set((index % columns - (rowWidth - 1) / 2f) * spacing, 0f, -(row + 1) * spacing)
        }
    }

    fun recalculateEnemyFormation(enemy: EnemyBrigade, road: Road) {
        val spacing = enemy.formationSpacing.coerceAtLeast(GameConfig.SOLDIER_SPACING)
        when (enemy.shape) {
            "column" -> recalculateFormation(enemy.soldiers, min(spacing * 5.5f, road.width), 1f, spacing)
            "wedge" -> wedge(enemy.soldiers, spacing, road)
            "loose" -> recalculateFormation(enemy.soldiers, maxFormationWidthAt(enemy.position.x, road, spacing), 1f, spacing * 1.9f)
            else -> recalculateFormation(
                enemy.soldiers,
                maxFormationWidthAt(enemy.position.x, road, enemy.formationSpacing),
                zDirection = 1f,
                spacing = enemy.formationSpacing
            )
        }
        keepOnRoad(enemy, road)
    }

    /** Rows of one, three, five: the point leads. Once as wide as the road, the rows stay that wide. */
    private fun wedge(soldiers: List<RegularSoldier>, spacing: Float, road: Road) {
        val widest = ((road.width - spacing) / spacing).toInt().coerceAtLeast(1)
        var first = 0
        var row = 0
        while (first < soldiers.size) {
            val places = min(row * 2 + 1, widest)
            val filled = min(places, soldiers.size - first)
            for (i in 0 until filled) {
                soldiers[first + i].localOffset.set((i - (places - 1) / 2f) * spacing, 0f, row * spacing)
            }
            first += filled
            row++
        }
    }

    /** Moves the whole brigade sideways until no soldier stands off the road. */
    private fun keepOnRoad(enemy: EnemyBrigade, road: Road) {
        if (enemy.soldiers.isEmpty()) return
        val margin = enemy.formationSpacing / 2f
        val low = road.leftBoundary + margin - enemy.soldiers.minOf { it.localOffset.x }
        val high = road.rightBoundary - margin - enemy.soldiers.maxOf { it.localOffset.x }
        enemy.position.x = if (low <= high) enemy.position.x.coerceIn(low, high) else (low + high) / 2f
    }

    fun updatePlayerFormation(player: PlayerBrigade, road: Road, alpha: Float) {
        recalculatePlayerFormation(player, road)
        updateFormation(player.soldiers, player.position, alpha)
    }

    fun updateEnemyFormation(enemy: EnemyBrigade, alpha: Float) {
        updateFormation(enemy.soldiers, enemy.position, alpha)
    }

    fun clampPlayerCenterX(player: PlayerBrigade, road: Road): Float {
        val aliveSoldiers = player.soldiers.filter { it.alive }
        if (aliveSoldiers.isEmpty()) return player.position.x.coerceIn(road.leftBoundary, road.rightBoundary)
        val minOffsetX = aliveSoldiers.minOf { it.localOffset.x }
        val maxOffsetX = aliveSoldiers.maxOf { it.localOffset.x }
        val minCenterX = road.leftBoundary - minOffsetX
        val maxCenterX = road.rightBoundary - maxOffsetX
        return if (minCenterX <= maxCenterX) {
            player.position.x.coerceIn(minCenterX, maxCenterX)
        } else {
            ((road.leftBoundary + road.rightBoundary) * 0.5f)
        }
    }

    fun playerFormationWidth(centerX: Float, road: Road, minimumWidth: Float = GameConfig.SOLDIER_SPACING): Float =
        min(road.width / 2f, maxFormationWidthAt(centerX, road, minimumWidth))

    fun maxFormationWidthAt(centerX: Float, road: Road, minimumWidth: Float = GameConfig.SOLDIER_SPACING): Float {
        val leftSpace = centerX - road.leftBoundary
        val rightSpace = road.rightBoundary - centerX
        return (2f * min(leftSpace, rightSpace))
            .coerceIn(minimumWidth.coerceAtLeast(GameConfig.SOLDIER_SPACING), road.width)
    }

    private fun updateFormation(soldiers: MutableList<RegularSoldier>, center: Vector3, alpha: Float) {
        soldiers.forEach { soldier ->
            if (soldier.alive) {
                val t = alpha.coerceIn(0f, 1f)
                val at = soldier.worldPosition
                val to = soldier.localOffset
                at.x += (center.x + to.x - at.x) * t
                at.y += (center.y + to.y - at.y) * t
                at.z += (center.z + to.z - at.z) * t
            }
        }
    }
}
