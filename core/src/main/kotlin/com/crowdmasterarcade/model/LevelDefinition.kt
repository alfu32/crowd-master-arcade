package com.crowdmasterarcade.model

data class LevelDefinition(
    val name: String,
    val roadLength: Float,
    val roadWidth: Float,
    val startingSoldiers: Int,
    val fireRate: Float,
    val projectilePool: Int,
    val projectileLength: Float,
    val maxFireRate: Float,
    val modelPaths: LevelModelPaths,
    val colors: LevelColors,
    val cards: List<CardDefinition>,
    val decorations: List<DecorationDefinition>,
    val backgroundDecorations: List<BackgroundDecorationDefinition>,
    val enemyBrigades: List<EnemyBrigadeDefinition>,
    val bosses: List<BossDefinition>,
    val age: Age? = null,
    val season: Season? = null,
    /** Name of the campaign the level belongs to; the menu groups by it. */
    val campaign: String? = null,
    /** Playable without winning the level before it (the first battle of a side campaign). */
    val unlocked: Boolean = false,
    val emplacements: List<EmplacementDefinition> = emptyList(),
    /** forest, village, plains or rocks. */
    val scenery: String? = null,
    /** dawn, noon, dusk or night. */
    val time: String? = null,
    val unitNames: Map<UnitClass, String> = emptyMap(),
    val unitModels: Map<UnitClass, String> = emptyMap(),
    /** False for a battle fought before anyone there could fly. */
    val aircraft: Boolean = true
)

data class EmplacementDefinition(
    val kind: EmplacementKind,
    val x: Float,
    val z: Float,
    val health: Float,
    val power: Float
)

data class LevelModelPaths(
    val soldier: String,
    val boss: String,
    val manpowerCard: String,
    val firepowerCard: String,
    val bulletPowerCard: String,
    val soldierLifeCard: String,
    val bulletRangeCard: String
)

data class LevelColors(
    val player: LevelColor,
    val enemy: LevelColor,
    val boss: LevelColor,
    val decoration: LevelColor
)

data class LevelColor(
    val red: Float,
    val green: Float,
    val blue: Float,
    val alpha: Float
) {
    companion object {
        val PLAYER = LevelColor(0.12f, 0.72f, 0.92f, 1f)
        val ENEMY = LevelColor(0.84f, 0.16f, 0.18f, 1f)
        val BOSS = LevelColor(0.36f, 0.14f, 0.58f, 1f)
        val DECORATION = LevelColor(0.55f, 0.52f, 0.47f, 1f)
    }
}

data class CardDefinition(
    val operation: CardOperation,
    val target: CardTarget,
    val value: Float,
    val x: Float,
    val z: Float,
    val modelPath: String?,
    /** The unit class of a unit gate or the perk of a weapon gate. */
    val variant: String? = null
)

data class EnemyBrigadeDefinition(
    val effective: Int,
    val unitStrength: Float,
    val name: String?,
    val x: Float,
    val z: Float,
    val modelPath: String?,
    val color: LevelColor?,
    val unit: String? = null,
    val charge: Float = 0f,
    /** line (default), column, wedge or loose. */
    val shape: String? = null
)

data class DecorationDefinition(
    val name: String,
    val power: Float,
    val x: Float,
    val z: Float,
    val modelPath: String,
    val color: LevelColor?
)

data class BackgroundDecorationDefinition(
    val name: String,
    val power: Float,
    val x: Float,
    val z: Float,
    val modelPath: String,
    val color: LevelColor?
)

data class BossDefinition(
    val power: Float,
    val name: String?,
    val x: Float,
    val z: Float,
    val modelPath: String?,
    val color: LevelColor?,
    val rank: BossRank = BossRank.BIG,
    val unit: String? = null,
    val structure: Structure? = null
)
