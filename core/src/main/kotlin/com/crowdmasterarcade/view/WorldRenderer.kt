package com.crowdmasterarcade.view

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Camera
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Mesh
import com.badlogic.gdx.graphics.OrthographicCamera
import com.badlogic.gdx.graphics.PerspectiveCamera
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.VertexAttribute
import com.badlogic.gdx.graphics.VertexAttributes.Usage
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.FrameBuffer
import com.badlogic.gdx.graphics.glutils.ShaderProgram
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Intersector
import com.badlogic.gdx.math.Matrix4
import com.badlogic.gdx.math.Plane
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.utils.GdxRuntimeException
import com.crowdmasterarcade.config.GameConfig
import com.crowdmasterarcade.controller.CardEffectSystem
import com.crowdmasterarcade.view.gfx.Trees
import com.crowdmasterarcade.model.Support
import com.crowdmasterarcade.model.Flora
import com.crowdmasterarcade.model.EmplacementKind
import com.crowdmasterarcade.model.BossRank
import com.crowdmasterarcade.controller.ShootingSystem
import com.crowdmasterarcade.model.Age
import com.crowdmasterarcade.model.AppModel
import com.crowdmasterarcade.model.Boss
import com.crowdmasterarcade.model.Card
import com.crowdmasterarcade.model.CardTarget
import com.crowdmasterarcade.model.Decoration
import com.crowdmasterarcade.model.GameState
import com.crowdmasterarcade.model.LevelColor
import com.crowdmasterarcade.model.Projectile
import com.crowdmasterarcade.model.ProjectileStyle
import com.crowdmasterarcade.model.RegularSoldier
import com.crowdmasterarcade.model.Rgb
import com.crowdmasterarcade.model.RoadStyle
import com.crowdmasterarcade.model.Season
import com.crowdmasterarcade.model.UnitClass
import com.crowdmasterarcade.view.gfx.FxBatch
import com.crowdmasterarcade.view.gfx.InstancedMesh
import com.crowdmasterarcade.view.gfx.Models
import com.crowdmasterarcade.view.gfx.Shaders
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Draws the battlefield: instanced models with shadows, scenery for the age, effects and gate text. */
class WorldRenderer {
    private companion object {
        private val HIDDEN_EDGE = Color(1f, 1f, 0f, 0.25f)
        const val SHADOW_SIZE = 2048
        const val GATE_TALL = 2.66f
        const val GATEWAY_TALL = 5f
        const val ROAD_START_Z = -28f
        const val VIEW_DISTANCE = 110f
        const val PI_F = PI.toFloat()

        /** Models and boss meshes of the bundled placeholders are replaced by the age's own. */
        const val PLACEHOLDER_SOLDIER = "assets/default-soldier.obj"
        const val PLACEHOLDER_BOSS = "assets/default-boss.obj"
        val PLACEHOLDER_SCENERY = setOf(
            "assets/default-decoration.obj", "assets/bannner.obj", "assets/triumphal-arch.obj",
            "assets/bigpill.obj", "assets/tunnel_section.obj", "assets/thorn.obj"
        )
        val FLYERS = listOf("drone", "fighter", "skimmer", "frigate", "cruiser", "battleship", "bomber", "hover")
    }

    /** One scenery object at a fixed distance along the march. */
    private class Prop(
        val mesh: InstancedMesh, val x: Float, val z: Float, val yaw: Float, val scale: Float, val tint: Rgb, val tintAll: Float,
        /** How far the wind bends it; 0 for anything built of stone. */
        val wind: Float = 0f
    )

    /** Sky and sunlight for the hour the battle is fought. */
    private class Hour(val top: Rgb?, val horizon: Rgb?, val mix: Float, val sun: Rgb, val dim: Float, val sunHeight: Float)

    private val camera = PerspectiveCamera(50f, 1280f, 720f)
    private val editorCamera = OrthographicCamera()
    private val models: Models
    private val fx = FxBatch()
    private val glowFx = FxBatch()
    private val modelShader: ShaderProgram
    private val depthShader: ShaderProgram
    private val fxShader: ShaderProgram
    private val skyShader: ShaderProgram
    private val skyMesh: Mesh
    private val shadowBuffer: FrameBuffer
    private val lightCamera = OrthographicCamera(46f, 46f)
    private val spriteBatch = SpriteBatch()
    private val font: BitmapFont
    private val layout = GlyphLayout()
    private val selectionRenderer = ShapeRenderer()
    private val screenMatrix = Matrix4()
    private val roadPlane = Plane(Vector3.Y, 0f)
    private val pickOut = Vector3()
    private val projectTmp = Vector3()
    private val editorTarget = Vector3()
    private var editorCameraInitialized = false
    private val sunDirection = Vector3(0.45f, 0.82f, -0.36f).nor()
    private val camRight = Vector3()
    private val camUp = Vector3()
    private val sideX = Vector3(1f, 0f, 0f)
    private val alongY = Vector3(0f, 1f, 0f)
    private val alongZ = Vector3(0f, 0f, 1f)
    private val tmpA = Vector3()
    private val tmpB = Vector3()

    val effects = Effects()
    val editorCameraController = EditorOrthoCameraController(editorCamera, editorTarget)

    private var sceneModel: AppModel? = null
    private val scenery = ArrayList<Prop>()
    private var time = 0f
    private var lastTravelled = 0f
    private var sinceVolley = 1f
    private var seenVolley = 0
    /** How far the camera has turned to watch the last commander fall. */
    private var focus = 0f

    init {
        if (Gdx.gl30 == null) throw GdxRuntimeException("OpenGL 3.0 or OpenGL ES 3.0 is required")
        models = Models()
        modelShader = Shaders.model()
        depthShader = Shaders.depth()
        fxShader = Shaders.fx()
        skyShader = Shaders.sky()
        skyMesh = Mesh(true, 6, 0, VertexAttribute(Usage.Position, 3, "a_position"))
        skyMesh.setVertices(floatArrayOf(-1f, -1f, 0f, 1f, -1f, 0f, 1f, 1f, 0f, -1f, -1f, 0f, 1f, 1f, 0f, -1f, 1f, 0f))
        shadowBuffer = FrameBuffer(Pixmap.Format.RGBA8888, SHADOW_SIZE, SHADOW_SIZE, true)
        font = gameFont()
    }

    fun render(appModel: AppModel) {
        val delta = Gdx.graphics.deltaTime.coerceAtMost(0.05f)
        val frozen = appModel.gameState == GameState.PAUSED
        prepareScene(appModel)
        val scroll = (appModel.travelled - lastTravelled).coerceIn(0f, 5f)
        lastTravelled = appModel.travelled
        appModel.events.forEach(effects::handle)
        appModel.events.clear()
        if (!frozen) {
            time += delta
            // The last blast plays out in slow motion.
            val pace = if (effects.finale >= 0f) 0.8f else appModel.runtimeConfig.gameSpeed.coerceIn(0.5f, 2f)
            effects.update(delta * pace, scroll)
            if (effects.finale >= 0f) focus = min(1f, focus + delta * 0.7f)
            sinceVolley += delta
            if (appModel.player.volley != seenVolley) {
                seenVolley = appModel.player.volley
                sinceVolley = 0f
            }
        }

        val width = Gdx.graphics.width
        val height = Gdx.graphics.height
        camera.viewportWidth = width.toFloat()
        camera.viewportHeight = height.toFloat()
        // A narrow window needs a wider view to keep the whole road in sight.
        camera.fieldOfView = (50f * max(1f, 1.4f / (width.toFloat() / height.coerceAtLeast(1)))).coerceAtMost(75f)
        val shake = effects.shake
        val shakeX = sin(time * 61f) * shake * 0.35f
        val shakeY = sin(time * 47f) * shake * 0.3f
        val followX = appModel.player.position.x
        camera.position.set(followX * 0.35f + shakeX, 7.4f + shakeY, -10.5f)
        camera.up.set(Vector3.Y)
        tmpA.set(followX * 0.2f + shakeX, 0f, 12f)
        appModel.bosses.firstOrNull { it.rank == BossRank.ULTRA && !it.alive }?.let { fallen ->
            val ease = focus * focus * (3f - 2f * focus)
            tmpA.lerp(tmpB.set(fallen.position.x, 2.2f, fallen.position.z), ease)
            camera.position.lerp(
                tmpB.set(fallen.position.x * 0.5f + shakeX, 8.5f + shakeY, fallen.position.z - 19f), ease
            )
        }
        camera.direction.set(tmpA).sub(camera.position).nor()
        camera.near = 0.3f
        camera.far = 400f
        camera.update()

        fill(appModel, camera.position.z, camera.position.z + VIEW_DISTANCE, lod = true)
        models.uploadAll()
        renderShadows(appModel.player.position.x, 16f)
        Gdx.gl.glViewport(0, 0, Gdx.graphics.backBufferWidth, Gdx.graphics.backBufferHeight)
        renderSky(appModel)
        renderModels(appModel, camera, fog = true)
        renderEffects(appModel, camera)
        models.clearAll()
        renderLabels(appModel)
    }

    fun renderEditor(
        appModel: AppModel,
        viewportX: Int,
        viewportY: Int,
        viewportWidth: Int,
        viewportHeight: Int,
        selection: EditorSelectionBox?
    ) {
        time += Gdx.graphics.deltaTime
        prepareScene(appModel)
        lastTravelled = appModel.travelled
        appModel.events.clear()
        effects.clear()
        setupEditorCamera(appModel, viewportWidth, viewportHeight)
        fill(appModel, ROAD_START_Z, maxSceneZ(appModel) + 6f, lod = false)
        models.uploadAll()
        renderShadows(editorTarget.x, editorTarget.z)
        Gdx.gl.glViewport(viewportX, viewportY, viewportWidth, viewportHeight)
        renderModels(appModel, editorCamera, fog = false)
        renderEffects(appModel, editorCamera)
        models.clearAll()
        selection?.let { renderSelectionBox(it) }
    }

    // ---- scene content ----

    private fun prepareScene(appModel: AppModel) {
        if (sceneModel === appModel) return
        sceneModel = appModel
        effects.clear()
        effects.airborne = appModel.aircraft != null
        sunDirection.set(0.45f, hour(appModel).sunHeight, -0.36f).nor()
        focus = 0f
        effects.style = appModel.age.projectile
        lastTravelled = appModel.travelled
        seenVolley = appModel.player.volley
        buildScenery(appModel)
    }

    /** Ground colours of the age, moved toward the season. */
    private fun groundColors(appModel: AppModel): Pair<Rgb, Rgb> {
        val theme = appModel.age.theme
        return when (appModel.levelData.season) {
            Season.SPRING -> mix(theme.ground, Rgb(0.45f, 0.68f, 0.30f), 0.45f) to mix(theme.groundAccent, Rgb(0.72f, 0.80f, 0.38f), 0.45f)
            Season.SUMMER -> mix(theme.ground, Rgb(0.74f, 0.66f, 0.34f), 0.3f) to mix(theme.groundAccent, Rgb(0.60f, 0.58f, 0.28f), 0.3f)
            Season.AUTUMN -> mix(theme.ground, Rgb(0.62f, 0.45f, 0.22f), 0.55f) to mix(theme.groundAccent, Rgb(0.72f, 0.36f, 0.14f), 0.45f)
            Season.WINTER -> mix(theme.ground, Rgb(0.90f, 0.93f, 0.98f), 0.82f) to mix(theme.groundAccent, Rgb(0.72f, 0.80f, 0.90f), 0.75f)
            null -> theme.ground to theme.groundAccent
        }
    }

    private fun foliage(appModel: AppModel, random: Random): Rgb {
        val crystal = appModel.age.theme.flora == Flora.CRYSTAL
        val choices = when {
            crystal -> listOf(Rgb(0.35f, 0.85f, 0.95f), Rgb(0.75f, 0.45f, 0.95f), Rgb(0.45f, 0.65f, 1f))
            appModel.levelData.season == Season.SPRING -> listOf(Rgb(0.42f, 0.70f, 0.28f), Rgb(0.95f, 0.66f, 0.76f), Rgb(0.34f, 0.62f, 0.26f))
            appModel.levelData.season == Season.AUTUMN -> listOf(Rgb(0.86f, 0.48f, 0.12f), Rgb(0.72f, 0.22f, 0.12f), Rgb(0.88f, 0.68f, 0.18f))
            appModel.levelData.season == Season.WINTER -> listOf(Rgb(0.86f, 0.90f, 0.95f), Rgb(0.45f, 0.55f, 0.52f), Rgb(0.93f, 0.95f, 1f))
            else -> listOf(Rgb(0.23f, 0.46f, 0.20f), Rgb(0.31f, 0.55f, 0.22f), Rgb(0.20f, 0.40f, 0.22f))
        }
        return choices[random.nextInt(choices.size)]
    }

    private fun species(appModel: AppModel): List<Trees.Species> {
        val season = appModel.levelData.season
        return when (appModel.age.theme.flora) {
            Flora.CRYSTAL -> listOf(Trees.Species.CRYSTAL)
            Flora.CYPRESS -> listOf(Trees.Species.CYPRESS, Trees.Species.OAK, Trees.Species.PALM, Trees.Species.POPLAR)
            Flora.PINE -> listOf(Trees.Species.PINE, Trees.Species.FIR, Trees.Species.BIRCH, Trees.Species.OAK)
            Flora.BROADLEAF -> listOf(Trees.Species.OAK, Trees.Species.BIRCH, Trees.Species.POPLAR, Trees.Species.FIR)
        }.let { kinds ->
            when (season) {
                Season.SPRING -> if (Trees.Species.CRYSTAL in kinds) kinds else kinds + Trees.Species.BLOSSOM
                Season.WINTER -> if (Trees.Species.CRYSTAL in kinds) kinds else
                    listOf(Trees.Species.FIR, Trees.Species.PINE, Trees.Species.DEAD, Trees.Species.BIRCH)
                else -> kinds
            }
        }
    }

    private fun buildScenery(appModel: AppModel) {
        scenery.clear()
        val random = Random(appModel.levelData.name.hashCode())
        val half = appModel.road.width / 2f
        val age = appModel.age
        val end = appModel.road.length + 90f
        val white = Rgb(1f, 1f, 1f)
        val style = appModel.levelData.scenery ?: listOf("forest", "village", "plains", "rocks")[random.nextInt(4)]
        val rockTint = if (appModel.levelData.season == Season.WINTER) Rgb(0.82f, 0.85f, 0.9f) else mix(age.theme.ground, Rgb(0.45f, 0.45f, 0.47f), 0.7f)
        val kinds = species(appModel)
        // A wood favours one or two kinds, so that no two places look alike.
        val favoured = kinds[random.nextInt(kinds.size)]
        fun kind() = if (random.nextFloat() < 0.5f) favoured else kinds[random.nextInt(kinds.size)]
        val trees = when (style) { "forest" -> 0.86f; "village" -> 0.55f; "plains" -> 0.3f; else -> 0.3f }
        val rocks = if (style == "rocks") 0.45f else 0.12f
        val perStep = if (style == "forest") 7 else 4
        fun tree(x: Float, z: Float, scale: Float) = Prop(
            models.tree(kind(), random.nextInt(Trees.VARIANTS)), x, z, random.nextFloat() * 6f, scale,
            foliage(appModel, random), 0.25f, 0.011f
        )
        var z = -20f
        while (z < end) {
            for (side in listOf(-1f, 1f)) {
                repeat(perStep) {
                    val x = side * (half + 1.7f + random.nextFloat() * 17f)
                    val at = z + random.nextFloat() * 5f
                    val roll = random.nextFloat()
                    scenery += when {
                        roll < trees -> tree(x, at, 0.65f + random.nextFloat() * 0.6f)
                        roll < trees + rocks -> Prop(models.rock(), x, at, random.nextFloat() * 6f, 0.4f + random.nextFloat() * (if (style == "rocks") 2.2f else 0.9f), rockTint, 1f)
                        else -> Prop(models.tuft(), x, at, random.nextFloat() * 6f, 0.8f + random.nextFloat(), foliage(appModel, random), 1f, 0.3f)
                    }
                }
                scenery += Prop(models.pillar(), side * (half + 0.55f), z, 0f, 0.8f, mix(age.theme.road, white, 0.35f), 1f)
            }
            z += 5f
        }
        if (age.buildings.isEmpty()) return
        val gap = when (style) { "village" -> 4.5f; "forest" -> 22f; "plains" -> 13f; else -> 18f }
        z = -6f
        var side = 1f
        while (z < end) {
            val name = age.buildings[random.nextInt(age.buildings.size)]
            val mesh = models.baked(age.buildingKey(name))
            val scale = (4.2f / max(mesh.data.width, mesh.data.depth).coerceAtLeast(0.5f)).coerceAtMost(2.6f)
            val x = side * (half + 4.4f + random.nextFloat() * 4f)
            scenery += Prop(mesh, x, z, -side * PI_F / 2f, scale, Rgb(0.75f, 0.35f, 0.25f), 0f)
            side = -side
            z += gap * (0.8f + random.nextFloat() * 0.5f)
        }
        // Keep trees out of the buildings and clear of the strongpoints.
        val built = scenery.filter { it.wind == 0f && it.mesh.data.width > 1.9f }
        scenery.removeAll { prop ->
            (prop.wind > 0f || prop.mesh.data.width <= 1.9f) &&
                (built.any { abs(it.x - prop.x) < 2.8f && abs(it.z - prop.z) < 2.8f } ||
                    appModel.emplacements.any { abs(it.position.x - prop.x) < 2.6f && abs(it.position.z + appModel.travelled - prop.z) < 3f })
        }
    }

    /** Gathers this frame's instances of every model. */
    private fun fill(appModel: AppModel, fromZ: Float, toZ: Float, lod: Boolean) {
        val editor = !lod
        val half = appModel.road.width / 2f
        val theme = appModel.age.theme

        // The ground and road are static quads; their pattern scrolls in the shader.
        val (ground, _) = groundColors(appModel)
        val middle = (fromZ + toZ) / 2f
        val span = toZ - fromZ + 120f
        models.plane().add(0f, -0.1f, middle, 0f, 90f, ground.r, ground.g, ground.b, 1f, length = span / 90f)
        val road = if (appModel.levelData.season == Season.WINTER && theme.roadStyle == RoadStyle.DIRT) {
            mix(theme.road, Rgb(0.9f, 0.92f, 0.96f), 0.4f)
        } else {
            theme.road
        }
        roadMesh(theme.roadStyle).add(0f, -0.03f, middle, 0f, appModel.road.width, road.r, road.g, road.b, 1f, length = span / appModel.road.width)
        val rail = mix(theme.road, Rgb(1f, 1f, 1f), 0.25f)
        for (x in listOf(appModel.road.leftBoundary - 0.2f, appModel.road.rightBoundary + 0.2f)) {
            models.rail().add(x, 0f, middle, 0f, 1f, rail.r, rail.g, rail.b, 1f, length = span)
        }

        val offset = appModel.travelled
        scenery.forEach { prop ->
            val z = prop.z - offset
            if (z > fromZ - 4f && z < toZ) {
                prop.mesh.add(
                    prop.x, 0f, z, prop.yaw, prop.scale, prop.tint.r, prop.tint.g, prop.tint.b, prop.tintAll,
                    phase = prop.x * 0.7f + prop.z * 0.4f, swing = -prop.wind
                )
            }
        }

        appModel.backgroundDecorations.forEach { if (it.active) addDecoration(it, appModel, half) }
        appModel.decorations.forEach { if (it.active) addDecoration(it, appModel, half) }

        val crowded = appModel.enemyBrigades.sumOf { if (it.alive) it.soldiers.size else 0 } > 700
        addPlayer(appModel, editor)
        appModel.enemyBrigades.forEach { brigade ->
            if (!brigade.alive) return@forEach
            val custom = brigade.modelPath != PLACEHOLDER_SOLDIER
            val color = brigade.color
            brigade.soldiers.forEach { soldier ->
                val z = soldier.worldPosition.z
                if (soldier.alive && z > fromZ && z < toZ) {
                    val far = lod && (z > 22f || crowded && z > 10f)
                    val unit = brigade.unit
                    val mesh = when {
                        unit != null -> models.baked(appModel.age.modelKey(unit), far)
                        custom -> models.obj(brigade.modelPath)
                        else -> models.baked(appModel.age.enemyKey, far)
                    }
                    addSoldier(mesh, soldier, color, PI_F, if (custom) 1f else scaleOf(mesh, 0.82f), custom, false)
                }
            }
        }

        var bossIndex = 0
        appModel.bosses.forEach { boss ->
            val index = bossIndex++
            val wreck = boss.rank == BossRank.ULTRA && !boss.alive && effects.finale in 0f..3.2f
            if (boss.active && (boss.alive || wreck) && boss.position.z < toZ) addBoss(appModel, boss, index)
        }
        addEmplacements(appModel, fromZ, toZ)
        addSupports(appModel)
        addFlyers(appModel)

        appModel.cards.forEach { card ->
            if (card.active && card.position.z > fromZ && card.position.z < toZ) addGate(appModel, card)
        }

        effects.corpses.forEach { corpse ->
            val custom = corpse.modelKey.endsWith(".obj")
            val mesh = when {
                custom && corpse.modelKey != PLACEHOLDER_SOLDIER -> models.obj(corpse.modelKey)
                custom -> models.baked(appModel.age.enemyKey, true)
                corpse.friendly -> models.baked(corpse.modelKey)
                else -> models.baked(appModel.age.enemyKey, true)
            }
            mesh.add(
                corpse.position.x, corpse.position.y, corpse.position.z, corpse.yaw, scaleOf(mesh, corpse.scale),
                corpse.color.r, corpse.color.g, corpse.color.b, pitch = corpse.pitch
            )
        }

        addMissiles(appModel)
    }

    private fun roadMesh(style: RoadStyle): InstancedMesh {
        // One plane per road surface, so each can have its own shader pattern.
        return models.prop("road-$style") { box(0f, -0.02f, 0f, 1f, 0.02f, 1f, com.crowdmasterarcade.view.gfx.Paint.TEAM) }
    }

    /** Figures stand about one unit high; wide machines are shrunk to fit their place in the ranks. */
    private fun scaleOf(mesh: InstancedMesh, figure: Float): Float {
        val width = mesh.data.width
        return if (width > 0.9f) min(figure, 1.3f / width) else figure
    }

    private fun addSoldier(
        mesh: InstancedMesh, soldier: RegularSoldier, color: LevelColor, yaw: Float, scale: Float,
        custom: Boolean, friendly: Boolean, hover: Float = 0f
    ) {
        val p = soldier.worldPosition
        val recoil = if (friendly) -0.14f * max(0f, 1f - sinceVolley * 9f) else 0f
        mesh.add(
            p.x, hover, p.z, yaw, scale, color.red, color.green, color.blue,
            tintAll = if (custom) 1f else 0f,
            phase = time * 10f + soldier.id % 13 * 0.9f,
            swing = if (hover > 0f) 0f else 0.65f,
            flash = if (soldier.hitFlash > 0f) 0.75f else 0f,
            pitch = recoil
        )
    }

    private fun addPlayer(appModel: AppModel, editor: Boolean) {
        val player = appModel.player
        val custom = appModel.levelData.modelPaths.soldier != PLACEHOLDER_SOLDIER
        val specials = HashMap<UnitClass, String>()
        player.soldiers.forEach { soldier ->
            if (!soldier.alive) return@forEach
            if (soldier.unitClass == UnitClass.TROOPER) {
                val mesh = if (custom) {
                    models.obj(appModel.levelData.modelPaths.soldier)
                } else {
                    models.baked(appModel.unitKey(UnitClass.TROOPER), !editor && player.soldiers.size > 500)
                }
                addSoldier(mesh, soldier, player.color, 0f, if (custom) 1f else scaleOf(mesh, 0.82f), custom, true)
            } else {
                val key = specials.getOrPut(soldier.unitClass) { appModel.unitKey(soldier.unitClass) }
                val mesh = models.baked(key)
                val flying = soldier.unitClass == UnitClass.AIR || FLYERS.any { it in key }
                val size = if (soldier.unitClass == UnitClass.CHAMPION) 1.02f else 0.9f
                val scale = min(size, (if (soldier.unitClass == UnitClass.AIR) 1.7f else 1.15f) / mesh.data.width.coerceAtLeast(0.1f))
                val bob = sin(time * 3f + soldier.id % 7) * 0.12f
                val hover = when {
                    soldier.unitClass == UnitClass.AIR -> ShootingSystem.AIR_HEIGHT + bob
                    flying -> 0.7f + bob
                    else -> 0f
                }
                addSoldier(mesh, soldier, player.color, 0f, scale, false, true, hover)
            }
        }
    }

    private fun bossUnit(appModel: AppModel, boss: Boss, index: Int): String =
        boss.unit ?: appModel.age.bosses[index % appModel.age.bosses.size]

    private fun bossMesh(appModel: AppModel, boss: Boss, index: Int): Pair<InstancedMesh, Float> {
        boss.structure?.let { structure ->
            val mesh = models.baked(appModel.age.structureKey(structure))
            val scale = min(
                boss.hitHalfWidth * 2f / max(mesh.data.width, mesh.data.depth).coerceAtLeast(0.3f),
                boss.hitHalfWidth * 2.4f / mesh.data.height.coerceAtLeast(0.3f)
            )
            return mesh to scale
        }
        if (boss.unit == null && boss.modelPath != PLACEHOLDER_BOSS) return models.obj(boss.modelPath) to 1f
        val mesh = models.baked(appModel.age.modelKey(bossUnit(appModel, boss, index)))
        val tall = when (boss.rank) {
            BossRank.MINI -> 2.6f
            BossRank.BIG -> 4.4f
            BossRank.ULTRA -> 6.8f
        }
        val scale = min(boss.hitHalfWidth * 2.3f / mesh.data.width.coerceAtLeast(0.3f), tall / mesh.data.height.coerceAtLeast(0.3f))
        return mesh to scale
    }

    // ---- what the editor draws its selection box around, sized as drawn ----

    fun gateBox(card: Card): EditorSelectionBox =
        boxOn(card.position.x, card.position.z, GameConfig.GATE_HALF_WIDTH + 0.25f, GATE_TALL, 0.3f)

    fun bossBox(appModel: AppModel, boss: Boss, index: Int): EditorSelectionBox {
        val (mesh, scale) = bossMesh(appModel, boss, index)
        return boxOn(
            boss.position.x, boss.position.z,
            max(boss.hitHalfWidth, mesh.data.width * scale / 2f), mesh.data.height * scale, boss.hitHalfDepth
        )
    }

    fun decorationBox(appModel: AppModel, decoration: Decoration): EditorSelectionBox {
        val p = decoration.position
        val half = appModel.road.width / 2f
        val mesh: InstancedMesh
        var scale = 1f
        if (decoration.modelPath !in PLACEHOLDER_SCENERY) {
            mesh = models.obj(decoration.modelPath)
        } else if (abs(p.x) < half - 1f) {
            // The gateway spans the whole road, wherever on it the landmark was put.
            return boxOn(0f, p.z, half + 1.2f, GATEWAY_TALL, 0.5f)
        } else if (appModel.age.buildings.isNotEmpty()) {
            mesh = models.baked(appModel.age.buildingKey(appModel.age.buildings.first()))
            scale = 3.5f / max(mesh.data.width, 0.5f)
        } else {
            return boxOn(p.x, p.z, 0.5f, 1f, 0.5f)
        }
        return boxOn(p.x, p.z, mesh.data.width * scale / 2f, mesh.data.height * scale, mesh.data.depth * scale / 2f)
    }

    private fun boxOn(x: Float, z: Float, halfWidth: Float, height: Float, halfDepth: Float) =
        EditorSelectionBox(x - halfWidth, 0f, z - halfDepth, x + halfWidth, height, z + halfDepth)

    private fun addBoss(appModel: AppModel, boss: Boss, index: Int) {
        val (mesh, scale) = bossMesh(appModel, boss, index)
        val color = boss.color
        if (boss.structure != null) {
            addStructure(boss, mesh, scale)
            return
        }
        val custom = boss.unit == null && boss.modelPath != PLACEHOLDER_BOSS
        val flying = !custom && FLYERS.any { it in bossUnit(appModel, boss, index) }
        // A dying giant shudders, flashes and sinks into its own fire.
        val dying = if (boss.alive) 0f else effects.finale
        val shudder = if (dying > 0f) sin(time * 70f) * 0.12f else 0f
        mesh.add(
            boss.position.x + shudder,
            (if (flying) 1.1f + sin(time * 2f) * 0.2f else 0f) - dying * 0.55f,
            boss.position.z, PI_F, scale,
            color.red, color.green, color.blue, tintAll = if (custom) 1f else 0f,
            phase = time * 5f, swing = 0.35f,
            flash = if (boss.hitFlash > 0f || dying > 0f && sin(time * 26f) > 0.3f) 0.45f else 0f,
            roll = dying * 0.09f
        )
    }

    private fun addStructure(boss: Boss, mesh: InstancedMesh, scale: Float) {
        val dying = if (boss.alive) 0f else effects.finale
        val x = boss.position.x + if (dying > 0f) sin(time * 70f) * 0.15f else 0f
        val z = boss.position.z
        // A falling citadel crumbles into the ground.
        mesh.add(
            x, -dying * 1.5f, z, PI_F, scale, boss.color.red, boss.color.green, boss.color.blue, 0.45f,
            flash = if (boss.hitFlash > 0f || dying > 0f && sin(time * 26f) > 0.3f) 0.45f else 0f,
            roll = dying * 0.05f
        )
        if (boss.alive) {
            fx.quad(x, 0.02f, z, sideX, alongZ, boss.hitHalfWidth * 1.3f, boss.hitHalfDepth * 1.3f, 0.9f, 0.15f, 0.1f, 0.35f, 1)
        }
    }

    private fun addEmplacements(appModel: AppModel, fromZ: Float, toZ: Float) {
        appModel.emplacements.forEach { post ->
            val p = post.position
            if (p.z < fromZ - 3f || p.z > toZ) return@forEach
            val mesh = models.baked(appModel.age.emplacementKey(post.kind))
            val wide = if (post.kind == EmplacementKind.REDOUBT) 4.2f else 2.4f
            val tall = if (post.kind == EmplacementKind.REDOUBT) 3.6f else 4.2f
            var scale = min(wide / max(mesh.data.width, mesh.data.depth).coerceAtLeast(0.3f), tall / mesh.data.height.coerceAtLeast(0.3f))
            // Ruins stay as a low, burnt stump.
            if (!post.alive) scale *= 0.7f
            val shade = if (post.alive) 1f else 0.16f
            mesh.add(
                p.x, if (post.alive) 0f else -0.5f, p.z, if (p.x > 0f) PI_F * 1.25f else PI_F * 0.75f, scale,
                0.85f * shade, 0.12f * shade, 0.12f * shade, if (post.alive) 0f else 0.85f,
                flash = if (post.hitFlash > 0f) 0.6f else 0f
            )
            if (post.alive) {
                fx.quad(p.x, 0.02f, p.z, sideX, alongZ, wide * 0.8f, wide * 0.8f, 0.9f, 0.15f, 0.1f, 0.35f, 1)
            } else if (Gdx.graphics.frameId % 7L == 0L) {
                effects.particle(p.x, 0.8f, p.z, 1.6f, 0.4f, 1.6f, 0.15f, 0.14f, 0.13f, 0.5f)?.vy = 1.4f
            }
        }
        // Shells in the air, and the ground they are about to hit.
        appModel.incoming.forEach { shell ->
            val t = (shell.elapsed / shell.duration).coerceIn(0f, 1f)
            val x = shell.from.x + (shell.target.x - shell.from.x) * t
            val y = shell.from.y + (shell.target.y - shell.from.y) * t + sin(t * PI_F) * 3f
            val z = shell.from.z + (shell.target.z - shell.from.z) * t
            models.shell().add(x, y, z, time * 6f, 1.7f, 0.2f, 0.16f, 0.14f, 1f, pitch = time * 8f)
            glowFx.quad(x, y, z, camRight, camUp, 0.55f, 0.55f, 1f, 0.4f, 0.1f, 0.85f, 0)
            effects.particle(x, y, z, 0.35f, 0.18f, 0.4f, 0.4f, 0.38f, 0.36f, 0.45f)
            fx.quad(shell.target.x, 0.04f, shell.target.z, sideX, alongZ, 1.7f, 1.7f, 1f, 0.2f, 0.1f, 0.3f + 0.6f * t, 1)
        }
    }

    /** Healers, priests and wagons march along the flanks of the column. */
    private fun addSupports(appModel: AppModel) {
        val player = appModel.player
        if (player.soldiers.isEmpty()) return
        val left = player.soldiers.minOf { it.worldPosition.x }
        val right = player.soldiers.maxOf { it.worldPosition.x }
        val half = appModel.road.width / 2f - 0.5f
        var slot = 0
        Support.entries.forEach { support ->
            val mesh = models.baked(appModel.age.supportKey(support))
            val color = when (support) {
                Support.MEDIC -> Rgb(0.95f, 0.97f, 0.95f)
                Support.PRIEST -> Rgb(0.95f, 0.78f, 0.25f)
                Support.SUPPLY -> Rgb(0.25f, 0.65f, 0.3f)
            }
            repeat(appModel.support(support)) {
                val side = if (slot % 2 == 0) -1f else 1f
                val x = (if (side < 0f) left - 1f else right + 1f).coerceIn(-half, half)
                val z = 0.4f + (slot / 2) * 1.5f
                val scale = min(0.95f, 1.5f / max(mesh.data.width, mesh.data.depth).coerceAtLeast(0.3f))
                mesh.add(x, 0f, z, 0f, scale, color.r, color.g, color.b, phase = time * 8f + slot, swing = 0.5f)
                fx.quad(x, 0.03f, z, sideX, alongZ, 0.7f, 0.7f, color.r, color.g, color.b, 0.55f, 1)
                slot++
            }
        }
    }

    private fun addFlyers(appModel: AppModel) {
        val aircraft = appModel.aircraft
        effects.flyers.forEach { flyer ->
            val p = flyer.position
            val v = flyer.velocity
            if (aircraft != null && flyer.gravity == 0f) {
                val mesh = models.baked(appModel.age.modelKey(aircraft))
                mesh.add(p.x, p.y, p.z, 0f, 2.6f / max(mesh.data.width, 0.3f), 0.2f, 0.65f, 1f)
                glowFx.quad(p.x, p.y + 0.2f, p.z - 2f, sideX, alongZ, 0.16f, 1.6f, 1f, 0.9f, 0.7f, 0.5f, 3)
            } else {
                val pitch = -atan2(v.y, sqrt(v.x * v.x + v.z * v.z))
                models.arrow().add(p.x, p.y, p.z, atan2(v.x, v.z), 2.4f, 0.95f, 0.9f, 0.8f, 1f, pitch = pitch)
                glowFx.quad(p.x, p.y, p.z, camRight, camUp, 0.22f, 0.22f, 1f, 0.55f, 0.15f, 0.8f, 0)
            }
        }
    }

    private fun addDecoration(decoration: Decoration, appModel: AppModel, half: Float) {
        val p = decoration.position
        val color = decoration.color
        if (decoration.modelPath !in PLACEHOLDER_SCENERY) {
            models.obj(decoration.modelPath).add(p.x, 0f, p.z, 0f, 1f, color.red, color.green, color.blue, 1f)
            return
        }
        val age = appModel.age
        if (abs(p.x) < half - 1f) {
            // A landmark on the road itself becomes a gateway to march through.
            val stone = mix(age.theme.road, Rgb(1f, 1f, 1f), 0.45f)
            for (x in listOf(-half - 0.7f, half + 0.7f)) {
                models.pillar().add(x, 0f, p.z, 0f, 1.7f, stone.r, stone.g, stone.b, 1f)
                models.gatePost().add(x, 0.9f, p.z, 0f, 1.7f, stone.r, stone.g, stone.b, 1f)
            }
            val span = appModel.road.width + 1.8f
            models.beam().add(0f, 4.75f, p.z, PI_F / 2f, 1f, stone.r, stone.g, stone.b, 1f, length = span)
            models.banner().add(0f, 4.05f, p.z, PI_F / 2f, 1f, color.red, color.green, color.blue, 1f, length = span * 0.45f)
        } else if (age.buildings.isNotEmpty()) {
            val mesh = models.baked(age.buildingKey(age.buildings.first()))
            mesh.add(p.x, 0f, p.z, PI_F, 3.5f / max(mesh.data.width, 0.5f), color.red, color.green, color.blue)
        }
    }

    private fun gateColor(card: Card): Rgb =
        when {
            !CardEffectSystem.isGood(card) -> Rgb(0.96f, 0.24f, 0.22f)
            card.target == CardTarget.STRIKE -> Rgb(1f, 0.45f, 0.05f)
            card.target == CardTarget.MEDIC || card.target == CardTarget.PRIEST || card.target == CardTarget.SUPPLY ->
                Rgb(0.25f, 0.85f, 0.35f)
            card.target == CardTarget.UNIT -> Rgb(1f, 0.72f, 0.12f)
            card.target == CardTarget.WEAPON -> Rgb(0.7f, 0.35f, 1f)
            card.operation == com.crowdmasterarcade.model.CardOperation.TIMES -> Rgb(0.1f, 0.85f, 0.55f)
            else -> Rgb(0.14f, 0.6f, 1f)
        }

    private fun addGate(appModel: AppModel, card: Card) {
        val c = gateColor(card)
        val x = card.position.x
        val z = card.position.z
        val half = GameConfig.GATE_HALF_WIDTH
        models.gatePost().add(x - half, 0f, z, 0f, 1f, c.r, c.g, c.b, 1f, glow = 0.55f)
        models.gatePost().add(x + half, 0f, z, 0f, 1f, c.r, c.g, c.b, 1f, glow = 0.55f)
        models.beam().add(x, 2.2f, z, PI_F / 2f, 1.3f, c.r, c.g, c.b, 1f, glow = 0.35f, length = half * 2f / 1.3f)
        val panel = 0.72f + 0.05f * sin(time * 4f + card.id)
        fx.quad(x, 1.2f, z, sideX, alongY, half - 0.1f, 1.05f, c.r, c.g, c.b, panel, 2)
        fx.quad(x, 0.02f, z, sideX, alongZ, half + 0.3f, 0.9f, c.r, c.g, c.b, 0.45f, 0)

        // What the gate gives hovers above it.
        val bob = 3.95f + sin(time * 2.4f + card.id) * 0.12f
        when (card.target) {
            CardTarget.UNIT -> {
                val mesh = models.baked(appModel.unitKey(CardEffectSystem.unitClassOf(card)))
                val scale = min(1.2f / mesh.data.height.coerceAtLeast(0.3f), 1.5f / mesh.data.width.coerceAtLeast(0.3f))
                mesh.add(x, bob - 0.75f, z, PI_F + sin(time * 1.4f) * 0.7f, scale, 1f, 0.78f, 0.2f)
            }
            CardTarget.WEAPON -> models.shell().add(x, bob - 0.4f, z, time * 2f, 2.2f, c.r, c.g, c.b, 1f, roll = 0.5f, glow = 0.7f)
            CardTarget.MEDIC, CardTarget.PRIEST, CardTarget.SUPPLY -> {
                val mesh = models.baked(appModel.age.supportKey(Support.valueOf(card.target.name)))
                val scale = min(1.2f / mesh.data.height.coerceAtLeast(0.3f), 1.6f / max(mesh.data.width, mesh.data.depth).coerceAtLeast(0.3f))
                mesh.add(x, bob - 0.75f, z, PI_F + time, scale, 0.3f, 0.9f, 0.4f)
            }
            CardTarget.STRIKE -> {
                val aircraft = appModel.aircraft
                if (aircraft != null) {
                    val mesh = models.baked(appModel.age.modelKey(aircraft))
                    mesh.add(x, bob - 0.3f, z, time * 1.2f, 1.8f / max(mesh.data.width, 0.3f), 1f, 0.55f, 0.1f)
                } else {
                    repeat(3) { i ->
                        models.arrow().add(x + (i - 1) * 0.4f, bob - 0.2f, z, 0f, 1.5f, 1f, 0.6f, 0.2f, 1f, pitch = 1.3f, glow = 0.6f)
                    }
                }
            }
            else -> if (card.modelPath !in setOf(
                    appModel.levelData.modelPaths.manpowerCard, appModel.levelData.modelPaths.firepowerCard,
                    appModel.levelData.modelPaths.bulletPowerCard, appModel.levelData.modelPaths.soldierLifeCard,
                    appModel.levelData.modelPaths.bulletRangeCard
                )
            ) {
                models.obj(card.modelPath).add(x, bob - 0.75f, z, 0f, 1f, c.r, c.g, c.b, 1f)
            }
        }
    }

    private fun addMissiles(appModel: AppModel) {
        val energyEnemy = Rgb(0.35f, 0.9f, 1f)
        var drawn = 0
        appModel.projectiles.forEach { projectile ->
            if (!projectile.active || drawn >= 2500) return@forEach
            drawn++
            if (projectile.gravity > 0f) {
                addShell(projectile)
                return@forEach
            }
            val p = projectile.position
            val v = projectile.velocity
            val speed = sqrt(v.x * v.x + v.y * v.y + v.z * v.z).coerceAtLeast(0.01f)
            val heavy = 0.8f + ((projectile.damage - 10f) / 90f).coerceIn(0f, 1.4f)
            tmpA.set(v).scl(1f / speed)
            // The streak's width stays turned toward the camera.
            tmpB.set(camera.position).sub(p).crs(tmpA).nor()
            val yaw = atan2(v.x, v.z)
            when (projectile.style) {
                ProjectileStyle.SPEAR, ProjectileStyle.ARROW, ProjectileStyle.BOLT -> {
                    val size = if (projectile.style == ProjectileStyle.SPEAR) 1.6f * heavy else 1.25f * heavy
                    models.arrow().add(p.x, p.y, p.z, yaw, size, 0.95f, 0.9f, 0.8f, 1f)
                    // A trail of disturbed air keeps a flight of arrows readable.
                    glowFx.quad(p.x, p.y, p.z - 0.55f, tmpB, tmpA, 0.035f * heavy, 0.5f, 1f, 0.95f, 0.8f, 0.55f, 3)
                }
                ProjectileStyle.BALL -> {
                    glowFx.quad(p.x, p.y, p.z, camRight, camUp, 0.09f * heavy, 0.09f * heavy, 1f, 0.82f, 0.45f, 1f, 0)
                    glowFx.quad(p.x, p.y, p.z - 0.3f, tmpB, tmpA, 0.04f * heavy, 0.34f, 0.95f, 0.9f, 0.8f, 0.6f, 3)
                }
                ProjectileStyle.TRACER -> {
                    glowFx.quad(p.x, p.y, p.z - 0.35f, tmpB, tmpA, 0.07f * heavy, 0.55f, 1f, 0.78f, 0.25f, 0.95f, 3)
                    glowFx.quad(p.x, p.y, p.z, camRight, camUp, 0.07f * heavy, 0.07f * heavy, 1f, 0.97f, 0.8f, 1f, 0)
                }
                ProjectileStyle.ENERGY -> {
                    val c = if (projectile.pierce > 0) Rgb(0.95f, 0.45f, 1f) else energyEnemy
                    glowFx.quad(p.x, p.y, p.z - 0.4f, tmpB, tmpA, 0.13f * heavy, 0.65f, c.r, c.g, c.b, 0.9f, 3)
                    glowFx.quad(p.x, p.y, p.z, camRight, camUp, 0.16f * heavy, 0.16f * heavy, c.r, c.g, c.b, 0.9f, 0)
                    glowFx.quad(p.x, p.y, p.z, camRight, camUp, 0.06f * heavy, 0.06f * heavy, 1f, 1f, 1f, 1f, 0)
                }
            }
            if (projectile.splashRadius > 0f) {
                glowFx.quad(p.x, p.y, p.z, camRight, camUp, 0.28f, 0.28f, 1f, 0.45f, 0.1f, 0.8f, 0)
            }
        }
    }

    private fun addShell(projectile: Projectile) {
        val p = projectile.position
        val energy = projectile.style == ProjectileStyle.ENERGY
        models.shell().add(p.x, p.y, p.z, time * 5f, 1.1f, 0.25f, 0.22f, 0.2f, 1f, pitch = time * 9f, glow = if (energy) 1f else 0f)
        if (energy) {
            glowFx.quad(p.x, p.y, p.z, camRight, camUp, 0.6f, 0.6f, 0.4f, 0.8f, 1f, 0.85f, 0)
        } else {
            glowFx.quad(p.x, p.y, p.z, camRight, camUp, 0.42f, 0.42f, 1f, 0.55f, 0.15f, 0.75f, 0)
        }
        if (Gdx.graphics.frameId % 2L == 0L) {
            effects.particle(p.x, p.y, p.z, 0.5f, 0.14f, 0.4f, 0.55f, 0.55f, 0.55f, 0.5f)
        }
    }

    // ---- passes ----

    private fun renderShadows(centerX: Float, centerZ: Float) {
        lightCamera.position.set(sunDirection).scl(60f).add(centerX, 0f, centerZ)
        lightCamera.up.set(Vector3.Z)
        lightCamera.direction.set(sunDirection).scl(-1f)
        lightCamera.near = 1f
        lightCamera.far = 140f
        lightCamera.update()
        shadowBuffer.begin()
        Gdx.gl.glClearColor(1f, 1f, 1f, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT or GL20.GL_DEPTH_BUFFER_BIT)
        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST)
        Gdx.gl.glDepthMask(true)
        Gdx.gl.glDisable(GL20.GL_BLEND)
        Gdx.gl.glDisable(GL20.GL_CULL_FACE)
        depthShader.bind()
        depthShader.setUniformf("u_wind", time)
        depthShader.setUniformMatrix("u_projView", lightCamera.combined)
        models.drawAll({ !isFlatGround(it) }) { it.draw(depthShader) }
        shadowBuffer.end()
    }

    private fun isFlatGround(mesh: InstancedMesh): Boolean = mesh.data.height < 0.05f

    private fun renderSky(appModel: AppModel) {
        val theme = appModel.age.theme
        val (top, horizon) = skyColors(appModel)
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST)
        Gdx.gl.glDisable(GL20.GL_BLEND)
        skyShader.bind()
        skyShader.setUniformf("u_top", top.r, top.g, top.b)
        skyShader.setUniformf("u_horizon", horizon.r, horizon.g, horizon.b)
        // Where the far end of the ground meets the sky on screen.
        projectTmp.set(camera.position.x, 0f, camera.position.z + 160f).prj(camera.combined)
        skyShader.setUniformf("u_horizonY", projectTmp.y)
        skyShader.setUniformf("u_stars", if (theme.skyTop.b < 0.45f && theme.skyTop.r < 0.1f) 1f else 0f)
        skyMesh.render(skyShader, GL20.GL_TRIANGLES)
        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST)
    }

    private fun skyColors(appModel: AppModel): Pair<Rgb, Rgb> {
        val theme = appModel.age.theme
        val (top, horizon) = if (appModel.levelData.season == Season.WINTER) {
            mix(theme.skyTop, Rgb(0.55f, 0.64f, 0.76f), 0.5f) to mix(theme.horizon, Rgb(0.88f, 0.91f, 0.95f), 0.6f)
        } else {
            theme.skyTop to theme.horizon
        }
        val hour = hour(appModel)
        return mix(top, hour.top ?: top, hour.mix) to mix(horizon, hour.horizon ?: horizon, hour.mix)
    }

    private fun hour(appModel: AppModel): Hour = when (appModel.levelData.time) {
        "dawn" -> Hour(Rgb(0.35f, 0.42f, 0.70f), Rgb(1f, 0.76f, 0.66f), 0.7f, Rgb(1f, 0.82f, 0.72f), 0.95f, 0.45f)
        "dusk" -> Hour(Rgb(0.24f, 0.18f, 0.42f), Rgb(0.98f, 0.52f, 0.26f), 0.75f, Rgb(1f, 0.68f, 0.45f), 0.95f, 0.4f)
        "night" -> Hour(Rgb(0.02f, 0.03f, 0.10f), Rgb(0.14f, 0.20f, 0.38f), 0.85f, Rgb(0.55f, 0.68f, 1f), 0.6f, 0.8f)
        else -> Hour(null, null, 0f, Rgb(1f, 1f, 1f), 1f, 0.82f)
    }

    private fun renderModels(appModel: AppModel, view: Camera, fog: Boolean) {
        val theme = appModel.age.theme
        val (top, horizon) = skyColors(appModel)
        val (_, accent) = groundColors(appModel)
        val hour = hour(appModel)
        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST)
        Gdx.gl.glDepthMask(true)
        Gdx.gl.glDisable(GL20.GL_BLEND)
        Gdx.gl.glDisable(GL20.GL_CULL_FACE)
        shadowBuffer.colorBufferTexture.bind(1)
        Gdx.gl.glActiveTexture(GL20.GL_TEXTURE0)
        modelShader.bind()
        modelShader.setUniformMatrix("u_projView", view.combined)
        modelShader.setUniformMatrix("u_shadowProj", lightCamera.combined)
        modelShader.setUniformi("u_shadowMap", 1)
        modelShader.setUniformf("u_shadowTexel", 1f / SHADOW_SIZE)
        modelShader.setUniformf("u_sunDir", sunDirection)
        val light = 0.78f * hour.dim
        modelShader.setUniformf("u_sunColor", theme.sunlight.r * hour.sun.r * light, theme.sunlight.g * hour.sun.g * light, theme.sunlight.b * hour.sun.b * light)
        modelShader.setUniformf("u_wind", time)
        val sky = mix(Rgb(0.62f, 0.64f, 0.70f), top, 0.22f)
        val bounce = mix(Rgb(0.36f, 0.34f, 0.32f), theme.ground, 0.25f)
        modelShader.setUniformf("u_skyColor", sky.r, sky.g, sky.b)
        modelShader.setUniformf("u_groundColor", bounce.r, bounce.g, bounce.b)
        modelShader.setUniformf("u_fogColor", horizon.r, horizon.g, horizon.b)
        modelShader.setUniformf("u_eye", view.position)
        if (fog) modelShader.setUniformf("u_fog", 42f, 118f) else modelShader.setUniformf("u_fog", 1000f, 2000f)
        modelShader.setUniformf("u_scroll", appModel.travelled)
        modelShader.setUniformf("u_roadHalf", appModel.road.width / 2f)
        modelShader.setUniformf("u_time", time)

        val road = roadMesh(theme.roadStyle)
        val ground = models.plane()
        val surface = when (theme.roadStyle) {
            RoadStyle.DIRT -> 2
            RoadStyle.COBBLE -> 3
            RoadStyle.ASPHALT -> 4
            RoadStyle.PLATING -> 5
        }
        modelShader.setUniformf("u_accent", accent.r, accent.g, accent.b)
        modelShader.setUniformi("u_surface", 1)
        ground.draw(modelShader)
        modelShader.setUniformi("u_surface", surface)
        if (theme.roadStyle == RoadStyle.PLATING) modelShader.setUniformf("u_accent", 0.25f, 0.85f, 1f)
        road.draw(modelShader)
        modelShader.setUniformi("u_surface", 0)
        models.drawAll({ it !== road && it !== ground }) { it.draw(modelShader) }
    }

    private fun renderEffects(appModel: AppModel, view: Camera) {
        camRight.set(view.direction).crs(view.up).nor()
        camUp.set(camRight).crs(view.direction).nor()
        effects.particles.forEach { p ->
            val t = 1f - p.life / p.span
            val size = p.from + (p.to - p.from) * t
            val alpha = p.a * min(1f, p.life / p.span * 2.2f)
            val batch = if (p.additive) glowFx else fx
            if (p.flat) {
                batch.quad(p.x, p.y, p.z, sideX, alongZ, size, size, p.r, p.g, p.b, alpha, p.kind)
            } else {
                // A sprite reaching under the ground would be cut off along a straight line.
                // Drawn nearer the eye and smaller it looks the same and clears the road.
                val eye = view.position
                val low = p.y - size
                val k = if (low < 0f) ((eye.y - 0.1f) / (eye.y - low)).coerceIn(0.05f, 1f) else 1f
                batch.quad(
                    eye.x + (p.x - eye.x) * k, eye.y + (p.y - eye.y) * k, eye.z + (p.z - eye.z) * k,
                    camRight, camUp, size * k, size * k, p.r, p.g, p.b, alpha, p.kind
                )
            }
        }
        addWeather(appModel)

        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST)
        Gdx.gl.glDepthMask(false)
        Gdx.gl.glEnable(GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)
        fxShader.bind()
        fxShader.setUniformMatrix("u_projView", view.combined)
        fxShader.setUniformf("u_time", time)
        fx.flush(fxShader)
        // The second batch holds light, which adds.
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE)
        glowFx.flush(fxShader)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)
        Gdx.gl.glDepthMask(true)
        Gdx.gl.glDisable(GL20.GL_BLEND)
    }

    /** Snow, leaves, petals or summer dust drifting through the view, by season. */
    private fun addWeather(appModel: AppModel) {
        val season = appModel.levelData.season ?: return
        val count = if (season == Season.WINTER) 260 else 90
        val random = Random(91)
        repeat(count) { i ->
            val speed = 0.7f + random.nextFloat()
            val x = -16f + random.nextFloat() * 32f + sin(time * speed + i) * 0.6f
            val y = 8f - ((time * speed * (if (season == Season.SUMMER) 0.15f else 1f) + random.nextFloat() * 8f) % 8f)
            val z = ((random.nextFloat() * 48f - appModel.travelled) % 48f + 48f) % 48f - 6f
            when (season) {
                Season.WINTER -> fx.quad(x, y, z, camRight, camUp, 0.055f, 0.055f, 1f, 1f, 1f, 0.9f, 0)
                Season.AUTUMN -> fx.quad(x, y, z, camRight, camUp, 0.09f, 0.05f, 0.85f, 0.4f + (i % 3) * 0.13f, 0.1f, 0.95f, 4)
                Season.SPRING -> fx.quad(x, y, z, camRight, camUp, 0.06f, 0.045f, 1f, 0.72f, 0.82f, 0.9f, 4)
                Season.SUMMER -> glowFx.quad(x, y * 0.5f, z, camRight, camUp, 0.035f, 0.035f, 1f, 0.9f, 0.55f, 0.55f, 0)
            }
        }
    }

    // ---- words over the battlefield ----

    private fun renderLabels(appModel: AppModel) {
        val width = Gdx.graphics.width.toFloat()
        val height = Gdx.graphics.height.toFloat()
        screenMatrix.setToOrtho2D(0f, 0f, width, height)
        spriteBatch.projectionMatrix = screenMatrix
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST)
        spriteBatch.begin()
        appModel.cards.asSequence()
            .filter { it.active && it.position.z > -2f && it.position.z < 58f }
            .sortedByDescending { it.position.z }
            .forEach { card ->
                val (figure, title) = CardEffectSystem.gateText(card, appModel.age, appModel.levelData.unitNames)
                word(figure, card.position.x, 1.6f, card.position.z, 1.1f, Color.WHITE)
                word(title.uppercase(), card.position.x, 0.5f, card.position.z, 0.5f, Color.WHITE)
            }
        var index = 0
        appModel.bosses.forEach { boss ->
            val i = index++
            if (!boss.active || !boss.alive || boss.position.z > 60f) return@forEach
            val (mesh, scale) = bossMesh(appModel, boss, i)
            val top = mesh.data.maxY * scale + 1.1f
            word(boss.name, boss.position.x, top + 0.55f, boss.position.z, if (boss.rank == BossRank.ULTRA) 0.75f else 0.55f, Color.WHITE)
            word(boss.health.coerceAtLeast(0f).toInt().toString(), boss.position.x, top, boss.position.z, 0.5f, Color.GOLD)
        }
        appModel.emplacements.forEach { post ->
            if (!post.alive || post.position.z > 50f || post.position.z < -1f) return@forEach
            val title = when (post.kind) {
                EmplacementKind.TOWER -> "TOWER"
                EmplacementKind.REDOUBT -> "REDOUBT"
                EmplacementKind.AIR_DEFENCE -> "AIR DEFENCE"
            }
            word(title, post.position.x * 0.92f, 4.7f, post.position.z, 0.45f, Color.SALMON)
            word("I".repeat(kotlin.math.ceil(post.health).toInt().coerceIn(1, 5)), post.position.x * 0.92f, 4.1f, post.position.z, 0.45f, Color.GOLD)
        }
        val count = appModel.player.soldiers.size
        if (count > 0 && appModel.finale == 0f) {
            val front = appModel.player.soldiers.maxOf { it.worldPosition.z }
            word(count.toString(), appModel.player.position.x, 2.3f, min(front, 2.5f), 0.6f, Color.WHITE)
        }
        effects.texts.forEach { text ->
            val c = Color(text.color.r, text.color.g, text.color.b, min(1f, text.life * 2f))
            word(text.text.uppercase(), text.position.x, text.position.y, text.position.z, text.size * 0.62f, c)
        }
        spriteBatch.end()
        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST)
    }

    /** Draws [text] centred on a world point, [size] world units high. */
    private fun word(text: String, x: Float, y: Float, z: Float, size: Float, color: Color) {
        projectTmp.set(x, y, z).sub(camera.position)
        val distance = projectTmp.dot(camera.direction)
        if (distance < 1f) return
        val pixelsPerUnit = camera.projection.values[Matrix4.M11] * Gdx.graphics.height / 2f / distance
        val scale = (size * pixelsPerUnit / font.data.capHeight * font.scaleY).coerceAtMost(2f)
        if (scale * 64f < 7f) return
        font.data.setScale(scale)
        layout.setText(font, text, color, 0f, com.badlogic.gdx.utils.Align.left, false)
        camera.project(projectTmp.set(x, y, z))
        font.draw(spriteBatch, layout, projectTmp.x - layout.width / 2f, projectTmp.y + layout.height / 2f)
        font.data.setScale(1f)
    }

    // ---- level editor ----

    fun editorWorldAt(
        screenX: Int,
        screenY: Int,
        appModel: AppModel,
        viewportX: Int,
        viewportY: Int,
        viewportWidth: Int,
        viewportHeight: Int
    ): Vector3? {
        setupEditorCamera(appModel, viewportWidth, viewportHeight)
        val ray = editorCamera.getPickRay(
            screenX.toFloat(),
            screenY.toFloat(),
            viewportX.toFloat(),
            viewportY.toFloat(),
            viewportWidth.toFloat(),
            viewportHeight.toFloat()
        )
        return if (Intersector.intersectRayPlane(ray, roadPlane, pickOut)) pickOut.cpy() else null
    }

    fun editorBoxContains(
        screenX: Int,
        screenY: Int,
        box: EditorSelectionBox,
        appModel: AppModel,
        viewportX: Int,
        viewportY: Int,
        viewportWidth: Int,
        viewportHeight: Int,
        padding: Float = 8f
    ): Boolean {
        setupEditorCamera(appModel, viewportWidth, viewportHeight)
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        box.corners().forEach { corner ->
            projectTmp.set(corner)
            editorCamera.project(projectTmp, viewportX.toFloat(), viewportY.toFloat(), viewportWidth.toFloat(), viewportHeight.toFloat())
            minX = min(minX, projectTmp.x)
            minY = min(minY, projectTmp.y)
            maxX = max(maxX, projectTmp.x)
            maxY = max(maxY, projectTmp.y)
        }
        val clickY = Gdx.graphics.height - screenY.toFloat()
        return screenX.toFloat() in (minX - padding)..(maxX + padding) &&
            clickY in (minY - padding)..(maxY + padding)
    }

    private fun setupEditorCamera(appModel: AppModel, viewportWidth: Int, viewportHeight: Int) {
        val aspect = viewportWidth.toFloat() / viewportHeight.coerceAtLeast(1).toFloat()
        val roadCenterZ = appModel.road.length * 0.5f
        editorCamera.viewportHeight = (appModel.road.length * 1.25f).coerceAtLeast(24f)
        editorCamera.viewportWidth = max(editorCamera.viewportHeight * aspect, appModel.road.width * 3f)
        if (!editorCameraInitialized) {
            editorTarget.set(0f, 0f, roadCenterZ)
            editorCamera.position.set(0f, 130f, roadCenterZ - appModel.road.length * 0.62f)
            editorCamera.up.set(Vector3.Y)
            editorCamera.lookAt(editorTarget)
            editorCamera.zoom = 1f
            editorCameraInitialized = true
        }
        constrainEditorTarget(appModel)
        editorCamera.near = 0.1f
        editorCamera.far = 600f
        editorCamera.update()
    }

    private fun constrainEditorTarget(appModel: AppModel) {
        val before = Vector3(editorTarget)
        editorTarget.x = editorTarget.x.coerceIn(appModel.road.leftBoundary, appModel.road.rightBoundary)
        editorTarget.y = 0f
        editorTarget.z = editorTarget.z.coerceIn(ROAD_START_Z, maxSceneZ(appModel) + 6f)
        editorCamera.position.add(editorTarget.x - before.x, editorTarget.y - before.y, editorTarget.z - before.z)
    }

    /**
     * The box stands around what is selected: edges in front of it are drawn solid over it, edges it
     * hides only show faintly through. Needs the scene's depth still in the buffer.
     */
    private fun renderSelectionBox(selection: EditorSelectionBox) {
        Gdx.gl.glLineWidth(2f)
        Gdx.gl.glEnable(GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST)
        drawEdges(selection, HIDDEN_EDGE)
        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST)
        // The bottom edges lie on the ground, at the same depth as it.
        Gdx.gl.glDepthFunc(GL20.GL_LEQUAL)
        drawEdges(selection, Color.YELLOW)
        Gdx.gl.glDepthFunc(GL20.GL_LESS)
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST)
        Gdx.gl.glDisable(GL20.GL_BLEND)
        Gdx.gl.glLineWidth(1f)
    }

    private fun drawEdges(selection: EditorSelectionBox, color: Color) {
        selectionRenderer.projectionMatrix = editorCamera.combined
        selectionRenderer.begin(ShapeRenderer.ShapeType.Line)
        selectionRenderer.color = color
        selection.edges().forEach { edge ->
            selectionRenderer.line(edge.first, edge.second)
        }
        selectionRenderer.end()
    }

    private fun maxSceneZ(appModel: AppModel): Float {
        var maxZ = ROAD_START_Z + appModel.road.length
        appModel.cards.filter { it.active }.forEach { maxZ = max(maxZ, it.position.z + 1f) }
        appModel.decorations.filter { it.active }.forEach { maxZ = max(maxZ, it.position.z + 2f) }
        appModel.backgroundDecorations.filter { it.active }.forEach { maxZ = max(maxZ, it.position.z + 2f) }
        appModel.bosses.filter { it.active && it.alive }.forEach { maxZ = max(maxZ, it.position.z + it.hitHalfDepth) }
        appModel.enemyBrigades.filter { it.alive }.forEach { brigade ->
            brigade.soldiers.filter { it.alive }.forEach { maxZ = max(maxZ, it.worldPosition.z + 0.4f) }
        }
        return maxZ
    }

    private fun mix(a: Rgb, b: Rgb, t: Float) = Rgb(a.r + (b.r - a.r) * t, a.g + (b.g - a.g) * t, a.b + (b.b - a.b) * t)

    fun dispose() {
        models.dispose()
        fx.dispose()
        glowFx.dispose()
        modelShader.dispose()
        depthShader.dispose()
        fxShader.dispose()
        skyShader.dispose()
        skyMesh.dispose()
        shadowBuffer.dispose()
        spriteBatch.dispose()
        font.region.texture.dispose()
        font.dispose()
        selectionRenderer.dispose()
    }

    data class EditorSelectionBox(
        val minX: Float,
        val minY: Float,
        val minZ: Float,
        val maxX: Float,
        val maxY: Float,
        val maxZ: Float
    ) {
        fun corners(): List<Vector3> =
            listOf(
                Vector3(minX, minY, minZ),
                Vector3(minX, minY, maxZ),
                Vector3(minX, maxY, minZ),
                Vector3(minX, maxY, maxZ),
                Vector3(maxX, minY, minZ),
                Vector3(maxX, minY, maxZ),
                Vector3(maxX, maxY, minZ),
                Vector3(maxX, maxY, maxZ)
            )

        fun edges(): List<Pair<Vector3, Vector3>> {
            val c = corners()
            return listOf(
                c[0] to c[1], c[0] to c[2], c[0] to c[4], c[3] to c[1], c[3] to c[2], c[3] to c[7],
                c[5] to c[1], c[5] to c[4], c[5] to c[7], c[6] to c[2], c[6] to c[4], c[6] to c[7]
            )
        }
    }
}

/** The outlined display font, filtered smoothly at any size. */
fun gameFont(): BitmapFont {
    val texture = Texture(Gdx.files.internal("fonts/game.png"), true)
    texture.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear)
    val font = BitmapFont(
        Gdx.files.internal("fonts/game.fnt"),
        com.badlogic.gdx.graphics.g2d.TextureRegion(texture),
        false
    )
    font.setUseIntegerPositions(false)
    return font
}
