package com.crowdmasterarcade.model

import com.badlogic.gdx.math.Vector3
import com.crowdmasterarcade.config.GameConfig
import com.crowdmasterarcade.controller.FormationSystem
import java.util.concurrent.atomic.AtomicLong

object AppModelFactory {
    // Ids only need to be unique, and levels may be simulated on several threads.
    private val ids = AtomicLong(1L)
    private val nextId: Long get() = ids.getAndIncrement()

    fun initAppModel(
        levelDefinition: LevelDefinition = DefaultLevels.ravenBend(),
        campaignContext: CampaignLevelContext = CampaignLevelContext.singleLevel(levelDefinition)
    ): AppModel {
        val road = Road(
            width = levelDefinition.roadWidth,
            length = levelDefinition.roadLength,
            leftBoundary = -levelDefinition.roadWidth / 2f,
            rightBoundary = levelDefinition.roadWidth / 2f
        )
        val playerSoldierSpacing = formationSpacing(levelDefinition.modelPaths.soldier)
        val player = PlayerBrigade(
            position = Vector3(0f, GameConfig.PLAYER_Y, GameConfig.PLAYER_Z),
            lateralSpeed = GameConfig.PLAYER_LATERAL_SPEED,
            soldiers = createSoldiers(levelDefinition.startingSoldiers),
            soldierHealth = GameConfig.SOLDIER_HEALTH,
            fireRate = levelDefinition.fireRate,
            fireCooldown = 0f,
            alive = true,
            color = levelDefinition.colors.player,
            formationSpacing = playerSoldierSpacing
        )
        FormationSystem.recalculatePlayerFormation(player, road)
        FormationSystem.updatePlayerFormation(player, road, 1f)

        val cards = levelDefinition.cards.mapTo(mutableListOf()) {
            card(it, levelDefinition.modelPaths, GameConfig.LEVEL_INTRO_DISTANCE)
        }
        val decorations = levelDefinition.decorations.mapTo(mutableListOf()) {
            decoration(it, levelDefinition.colors, GameConfig.LEVEL_INTRO_DISTANCE)
        }
        val backgroundDecorations = levelDefinition.backgroundDecorations.mapTo(mutableListOf()) {
            backgroundDecoration(it, levelDefinition.colors, GameConfig.LEVEL_INTRO_DISTANCE)
        }
        val enemies = levelDefinition.enemyBrigades.mapIndexedTo(mutableListOf()) { index, definition ->
            enemy(definition, index + 1, road, levelDefinition.modelPaths, levelDefinition.colors, GameConfig.LEVEL_INTRO_DISTANCE)
        }
        val bosses = levelDefinition.bosses.mapIndexedTo(mutableListOf()) { index, definition ->
            boss(definition, index + 1, levelDefinition.modelPaths, levelDefinition.colors, GameConfig.LEVEL_INTRO_DISTANCE)
        }
        val projectileLifeSeconds = levelDefinition.projectileLength / GameConfig.PROJECTILE_SPEED

        val age = levelDefinition.age
            ?: Age.forLevel(campaignContext.levelNumber, campaignContext.totalLevels)

        return AppModel(
            age = age,
            emplacements = levelDefinition.emplacements.mapTo(mutableListOf()) {
                Emplacement(it.kind, Vector3(it.x, 0f, it.z + GameConfig.LEVEL_INTRO_DISTANCE), it.health, it.power)
            },
            gameState = GameState.RUNNING,
            player = player,
            enemyBrigades = enemies,
            cards = cards,
            projectiles = MutableList(levelDefinition.projectilePool) { projectile(active = false) },
            decorations = decorations,
            backgroundDecorations = backgroundDecorations,
            road = road,
            background = Background(theme = "training-ground"),
            bosses = bosses,
            levelData = LevelData(
                name = levelDefinition.name,
                startingSoldiers = levelDefinition.startingSoldiers,
                modelPaths = levelDefinition.modelPaths,
                levelNumber = campaignContext.levelNumber,
                totalLevels = campaignContext.totalLevels,
                season = levelDefinition.season,
                campaign = levelDefinition.campaign,
                scenery = levelDefinition.scenery,
                time = levelDefinition.time,
                unitNames = levelDefinition.unitNames,
                unitModels = levelDefinition.unitModels,
                aircraft = levelDefinition.aircraft
            ),
            runtimeConfig = RuntimeConfig(
                maxFireRate = levelDefinition.maxFireRate,
                projectileSpeed = GameConfig.PROJECTILE_SPEED,
                projectileDamage = GameConfig.PROJECTILE_DAMAGE,
                projectileLifeSeconds = projectileLifeSeconds,
                gameSpeed = GameConfig.INITIAL_GAME_SPEED
            ),
            scoreData = ScoreData(
                levelPoints = 0f,
                levelPossiblePoints = campaignContext.levelPossiblePoints,
                previousPlayerPoints = campaignContext.previousPlayerPoints,
                previousPossiblePoints = campaignContext.previousPossiblePoints
            )
        )
    }

    fun createSoldiers(count: Int, health: Float = GameConfig.SOLDIER_HEALTH): MutableList<RegularSoldier> =
        MutableList(count.coerceAtLeast(0)) {
            RegularSoldier(
                id = nextId,
                localOffset = Vector3(),
                worldPosition = Vector3(),
                health = health,
                alive = true
            )
        }

    private fun card(definition: CardDefinition, levelModels: LevelModelPaths, zOffset: Float): Card =
        Card(
            id = nextId,
            operation = definition.operation,
            target = definition.target,
            value = definition.value,
            modelPath = definition.modelPath ?: when (definition.target) {
                CardTarget.MANPOWER -> levelModels.manpowerCard
                CardTarget.FIREPOWER -> levelModels.firepowerCard
                CardTarget.BULLET_POWER -> levelModels.bulletPowerCard
                CardTarget.SOLDIER_LIFE -> levelModels.soldierLifeCard
                CardTarget.BULLET_RANGE -> levelModels.bulletRangeCard
                CardTarget.UNIT -> levelModels.manpowerCard
                CardTarget.WEAPON -> levelModels.firepowerCard
                CardTarget.STRIKE, CardTarget.MEDIC, CardTarget.PRIEST, CardTarget.SUPPLY -> levelModels.manpowerCard
            },
            position = Vector3(definition.x, 0.7f, definition.z + zOffset),
            speed = GameConfig.CARD_SPEED,
            active = true,
            variant = definition.variant
        )

    private fun enemy(
        definition: EnemyBrigadeDefinition,
        index: Int,
        road: Road,
        levelModels: LevelModelPaths,
        levelColors: LevelColors,
        zOffset: Float
    ): EnemyBrigade {
        val soldiers = createSoldiers(definition.effective)
        soldiers.forEach { it.health = definition.unitStrength }
        val modelPath = definition.modelPath ?: levelModels.soldier
        val brigade = EnemyBrigade(
            id = nextId,
            name = definition.name ?: "brigade $index",
            position = Vector3(definition.x, GameConfig.PLAYER_Y, definition.z + zOffset),
            speed = GameConfig.ENEMY_SPEED,
            unitStrength = definition.unitStrength,
            modelPath = modelPath,
            color = definition.color ?: levelColors.enemy,
            soldiers = soldiers,
            alive = true,
            formationSpacing = formationSpacing(modelPath),
            unit = definition.unit,
            charge = definition.charge,
            shape = definition.shape
        )
        FormationSystem.recalculateEnemyFormation(brigade, road)
        FormationSystem.updateEnemyFormation(brigade, 1f)
        return brigade
    }

    private fun decoration(definition: DecorationDefinition, levelColors: LevelColors, zOffset: Float): Decoration =
        Decoration(
            id = nextId,
            name = definition.name,
            position = Vector3(definition.x, 0.7f, definition.z + zOffset),
            health = definition.power,
            maxHealth = definition.power,
            modelPath = definition.modelPath,
            color = definition.color ?: levelColors.decoration,
            active = true
        )

    private fun backgroundDecoration(
        definition: BackgroundDecorationDefinition,
        levelColors: LevelColors,
        zOffset: Float
    ): Decoration =
        Decoration(
            id = nextId,
            name = definition.name,
            position = Vector3(definition.x, 0.7f, definition.z + zOffset),
            health = definition.power,
            maxHealth = definition.power,
            modelPath = definition.modelPath,
            color = definition.color ?: levelColors.decoration,
            active = true
        )

    private fun boss(
        definition: BossDefinition,
        index: Int,
        levelModels: LevelModelPaths,
        levelColors: LevelColors,
        zOffset: Float
    ): Boss =
        (definition.modelPath ?: levelModels.boss).let { modelPath ->
            val footprint = ModelFootprintCatalog.footprint(modelPath)
            val size = when (definition.rank) {
                BossRank.MINI -> 0.75f
                BossRank.BIG -> 1f
                BossRank.ULTRA -> 1.6f
            }
            // A building's size comes from its rank, not from the soldier model a level names.
            val built = definition.structure != null
            val half = when (definition.rank) {
                BossRank.MINI -> 1.4f
                BossRank.BIG -> 2.6f
                BossRank.ULTRA -> 4.5f
            }
            Boss(
                name = definition.name
                    ?: definition.structure?.name?.lowercase()?.replaceFirstChar { it.uppercase() }
                    ?: "General $index",
                position = Vector3(definition.x, 1.2f, definition.z + zOffset),
                health = definition.power,
                maxHealth = definition.power,
                modelPath = modelPath,
                color = definition.color ?: levelColors.boss,
                hitHalfWidth = if (built) half else footprint.halfWidth * size,
                hitHalfDepth = if (built) half * 0.8f else footprint.halfDepth * size,
                speed = GameConfig.BOSS_SPEED,
                active = true,
                alive = true,
                rank = definition.rank,
                unit = definition.unit,
                structure = definition.structure
            )
        }

    private fun projectile(active: Boolean): Projectile =
        Projectile(nextId, Vector3(), Vector3(), GameConfig.PROJECTILE_DAMAGE, remainingLife = 0f, active)

    private fun formationSpacing(modelPath: String): Float {
        val footprint = ModelFootprintCatalog.footprint(modelPath, GameConfig.SOLDIER_SPACING * 0.5f)
        val planarSize = maxOf(footprint.halfWidth * 2f, footprint.halfDepth * 2f)
        return maxOf(GameConfig.SOLDIER_SPACING, planarSize * 1.04f)
    }
}

data class CampaignLevelContext(
    val levelNumber: Int,
    val totalLevels: Int,
    val levelPossiblePoints: Float,
    val previousPlayerPoints: Float,
    val previousPossiblePoints: Float
) {
    companion object {
        fun singleLevel(levelDefinition: LevelDefinition): CampaignLevelContext =
            CampaignLevelContext(
                levelNumber = 1,
                totalLevels = 1,
                levelPossiblePoints = possiblePoints(levelDefinition),
                previousPlayerPoints = 0f,
                previousPossiblePoints = 0f
            )

        fun possiblePoints(levelDefinition: LevelDefinition): Float =
            levelDefinition.enemyBrigades.sumOf { it.effective.toDouble() * it.unitStrength.toDouble() }.toFloat() +
                levelDefinition.bosses.sumOf { it.power.toDouble() }.toFloat()
    }
}
