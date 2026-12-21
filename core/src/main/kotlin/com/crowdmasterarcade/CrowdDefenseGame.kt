package com.crowdmasterarcade

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputMultiplexer
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.PixmapIO
import com.crowdmasterarcade.audio.AudioDirector
import com.crowdmasterarcade.controller.Autopilot
import com.crowdmasterarcade.controller.GameController
import com.crowdmasterarcade.controller.InputController
import com.crowdmasterarcade.model.AppModel
import com.crowdmasterarcade.model.AppModelFactory
import com.crowdmasterarcade.model.CampaignLevelContext
import com.crowdmasterarcade.model.CampaignStats
import com.crowdmasterarcade.model.GameState
import com.crowdmasterarcade.model.InputState
import com.crowdmasterarcade.model.LevelCatalog
import com.crowdmasterarcade.model.LevelDefinition
import com.crowdmasterarcade.model.ResourceHome
import com.crowdmasterarcade.view.CampaignMenuView
import com.crowdmasterarcade.view.GameView
import com.crowdmasterarcade.view.SupportOverlay
import com.crowdmasterarcade.view.LevelEditorView

class CrowdDefenseGame(private val capture: Capture? = null) : ApplicationAdapter() {
    private var frame = 0
    private var graphicsOk = true
    private lateinit var appModel: AppModel
    private lateinit var levels: List<LevelDefinition>
    private lateinit var controller: GameController
    private lateinit var inputController: InputController
    private lateinit var inputState: InputState
    private var view: GameView? = null
    private var editorView: LevelEditorView? = null
    private lateinit var menuView: CampaignMenuView
    private lateinit var support: SupportOverlay
    /** A battle that plays itself behind the menu: the selected level. */
    private var demo: AppModel? = null
    private var demoIndex = -1
    private val demoInput = InputState()
    private lateinit var campaignStats: CampaignStats
    private var levelIndex = 0
    private var screen = AppScreen.MENU
    private var campaignMode = true
    /** Silent while footage is being taken. */
    private var audio: AudioDirector? = null

    override fun create() {
        ResourceHome.initialize()
        if (!GraphicsCheck.passes()) {
            graphicsOk = false
            Gdx.app.exit()
            return
        }
        levels = LevelCatalog.load()
        campaignStats = CampaignStats()
        campaignStats.reindex(levels.map { it.name })
        levelIndex = campaignStats.lastSelectedLevel(levels.size) - 1
        controller = GameController()
        inputController = InputController()
        inputState = InputState()
        if (capture == null) audio = AudioDirector()
        menuView = createMenuView()
        menuView.showAudio(audio?.musicOn != false, audio?.soundOn != false)
        support = SupportOverlay()
        listenToMenu()
        capture?.level?.let { wanted ->
            if (wanted == "support") {
                support.open()
                return@let
            }
            // "edit:<name>" opens the level editor instead of playing.
            val name = wanted.removePrefix("edit:")
            val index = levels.indexOfFirst { it.name.contains(name) }.coerceAtLeast(0)
            if (wanted.startsWith("edit:")) openEditor(index) else startGame(index, campaign = false)
        }
    }

    override fun render() {
        if (!graphicsOk) return
        // M and N switch the music and the sounds, except while the editor may be typing.
        if (screen != AppScreen.EDITOR) {
            if (Gdx.input.isKeyJustPressed(Input.Keys.M)) toggleMusic()
            if (Gdx.input.isKeyJustPressed(Input.Keys.N)) toggleSound()
        }
        renderScreen()
        capture?.let { captureFrame(it) }
    }

    override fun dispose() {
        if (!graphicsOk) return
        audio?.dispose()
    }

    private fun toggleMusic() {
        audio?.let { it.musicOn = !it.musicOn }
        menuView.showAudio(audio?.musicOn != false, audio?.soundOn != false)
    }

    private fun toggleSound() {
        audio?.let { it.soundOn = !it.soundOn }
        menuView.showAudio(audio?.musicOn != false, audio?.soundOn != false)
    }

    /** Saves the frames the capture asks for, then leaves. */
    private fun captureFrame(capture: Capture) {
        frame += 1
        if (frame in capture.frames) {
            val pixmap = Pixmap.createFromFrameBuffer(0, 0, Gdx.graphics.backBufferWidth, Gdx.graphics.backBufferHeight)
            PixmapIO.writePNG(Gdx.files.absolute("${capture.directory}/${capture.name}-$frame.png"), pixmap, 6, true)
            pixmap.dispose()
        }
        if (frame >= (capture.frames.maxOrNull() ?: 0)) Gdx.app.exit()
    }

    private fun renderScreen() {
        when (screen) {
            AppScreen.MENU -> renderMenu()
            AppScreen.GAME -> renderGame()
            AppScreen.EDITOR -> renderEditor()
        }
        // The coffee button belongs to the menu alone.
        if (screen == AppScreen.MENU) support.render()
    }

    /** The coffee button hears the pointer before the menu under it. */
    private fun listenToMenu() {
        Gdx.input.inputProcessor = InputMultiplexer(support.stage, menuView.stage)
    }

    private fun renderMenu() {
        if (support.isOpen) {
            if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE)) support.close()
        } else {
            if (Gdx.input.isKeyJustPressed(Input.Keys.UP)) menuView.moveSelection(-1)
            if (Gdx.input.isKeyJustPressed(Input.Keys.DOWN)) menuView.moveSelection(1)
            if (Gdx.input.isKeyJustPressed(Input.Keys.ENTER)) menuView.activatePlay()
            if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE)) Gdx.app.exit()
        }
        // Play may just have left the menu.
        if (screen != AppScreen.MENU) return
        renderDemo()
        menuView.render()
    }

    private fun renderDemo() {
        // The battle behind the menu is silent scenery; only the title music plays.
        audio?.menu()
        val index = menuView.selectedIndex
        val battle = demo?.takeIf { demoIndex == index && it.gameState == GameState.RUNNING }
            ?: AppModelFactory.initAppModel(
                levels[index],
                CampaignLevelContext(index + 1, levels.size, CampaignLevelContext.possiblePoints(levels[index]), 0f, 0f)
            ).also {
                demo = it
                demoIndex = index
                // Marched ahead a little, so that the first thing seen is already a fight.
                repeat(360) { _ ->
                    Autopilot.steer(it, demoInput)
                    controller.changeAppModelState(it, demoInput, 1f / 60f)
                    it.events.clear()
                }
            }
        Autopilot.steer(battle, demoInput)
        controller.changeAppModelState(battle, demoInput, Gdx.graphics.deltaTime)
        gameView().presentBackdrop(battle)
    }

    private fun renderEditor() {
        if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE)) {
            editorView?.let { /* let the editor exit button handle dirty confirmations */ }
        }
        editorView?.render()
    }

    private fun renderGame() {
        if (Gdx.input.isKeyJustPressed(Input.Keys.R)) {
            restartLevel()
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.C) && appModel.gameState == GameState.WON) {
            continueAfterWin()
            return
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE)) {
            returnToMenuFromGame()
            return
        }

        val previousState = appModel.gameState
        if (capture == null) {
            inputController.readInput(inputState)
            controller.changeAppModelState(appModel, inputState, Gdx.graphics.deltaTime)
        } else {
            // Footage plays itself at a steady step, however slowly frames are drawn.
            // Stretches that no shot needs are simulated without being drawn.
            while (capture.frames.none { it - frame in 0..45 } && capture.frames.any { it > frame }) {
                Autopilot.steer(appModel, inputState)
                controller.changeAppModelState(appModel, inputState, 1f / 60f)
                appModel.events.clear()
                frame += 1
            }
            Autopilot.steer(appModel, inputState)
            controller.changeAppModelState(appModel, inputState, 1f / 60f)
        }
        if (previousState == GameState.RUNNING && appModel.gameState in setOf(GameState.WON, GameState.LOST)) {
            recordCompletionIfNeeded()
        }
        audio?.follow(appModel)
        view?.presentAppModel(appModel)
    }

    private fun loadLevel(index: Int): AppModel {
        campaignStats.recordSelectedLevel(index + 1)
        val level = levels[index]
        val levelNumber = index + 1
        val previousTotals = campaignStats.totalsBefore(levelNumber)
        return AppModelFactory.initAppModel(
            level,
            CampaignLevelContext(
                levelNumber = levelNumber,
                totalLevels = levels.size,
                levelPossiblePoints = CampaignLevelContext.possiblePoints(level),
                previousPlayerPoints = previousTotals.playerPoints,
                previousPossiblePoints = previousTotals.possiblePoints
            )
        )
    }

    private fun recordCompletionIfNeeded() {
        if (appModel.completionRecorded || appModel.gameState !in setOf(GameState.WON, GameState.LOST)) return
        campaignStats.record(appModel)
        appModel.completionRecorded = true
    }

    private fun createMenuView(): CampaignMenuView =
        CampaignMenuView(
            levels = levels,
            stats = campaignStats,
            initialSelection = levelIndex,
            onPlay = { index -> startGame(index, campaign = true) },
            onTest = { index -> startGame(index, campaign = false) },
            onEdit = { index -> openEditor(index) },
            onCreate = { createLevel() },
            onDelete = { index -> deleteLevel(index) },
            onToggleMusic = { toggleMusic() },
            onToggleSound = { toggleSound() },
            onResetHome = {
                ResourceHome.resetFromPackagedAssets()
                levels = LevelCatalog.load()
                campaignStats = CampaignStats()
                levelIndex = campaignStats.lastSelectedLevel(levels.size) - 1
                menuView.refresh(levels, campaignStats)
            },
            onExit = { Gdx.app.exit() }
        )

    private fun openEditor(index: Int) {
        val files = LevelCatalog.resourceHomeLevelFiles()
        if (levels.isEmpty() || index !in levels.indices) return
        val target = files.getOrNull(index) ?: LevelCatalog.createResourceHomeLevelFile(levels[index])
        editorView?.dispose()
        editorView = LevelEditorView(
            level = levels[index],
            targetFile = target,
            onExit = { closeEditor() },
            onSaved = { reloadLevels(index) }
        )
        Gdx.input.inputProcessor = editorView?.inputProcessor
        screen = AppScreen.EDITOR
    }

    private fun createLevel() {
        val base = levels.getOrNull(levelIndex) ?: return
        val newLevel = base.copy(
            name = "New Level ${levels.size + 1}",
            campaign = "My levels",
            unlocked = true,
            cards = emptyList(),
            decorations = emptyList(),
            backgroundDecorations = emptyList(),
            enemyBrigades = emptyList(),
            bosses = emptyList()
        )
        val file = LevelCatalog.createResourceHomeLevelFile(newLevel)
        levels = LevelCatalog.load()
        levelIndex = LevelCatalog.resourceHomeLevelFiles().indexOfFirst { it.path() == file.path() }.coerceAtLeast(0)
        menuView.refresh(levels, campaignStats)
        openEditor(levelIndex)
    }

    private fun deleteLevel(index: Int) {
        val file = LevelCatalog.resourceHomeLevelFiles().getOrNull(index) ?: return
        file.delete()
        reloadLevels((index - 1).coerceAtLeast(0))
    }

    private fun closeEditor() {
        editorView?.dispose()
        editorView = null
        reloadLevels(levelIndex)
        listenToMenu()
        screen = AppScreen.MENU
    }

    private fun reloadLevels(preferredIndex: Int) {
        demo = null
        levels = LevelCatalog.load()
        campaignStats.reindex(levels.map { it.name })
        levelIndex = preferredIndex.coerceIn(0, (levels.size - 1).coerceAtLeast(0))
        campaignStats.recordSelectedLevel(levelIndex + 1)
        menuView.refresh(levels, campaignStats)
    }

    private fun startGame(index: Int, campaign: Boolean) {
        levelIndex = index.coerceIn(0, levels.lastIndex)
        campaignMode = campaign
        appModel = loadLevel(levelIndex)
        gameView()
        Gdx.input.inputProcessor = view?.uiStage
        screen = AppScreen.GAME
    }

    private fun gameView(): GameView = view ?: GameView(
        onPause = { pauseGame() },
        onContinue = { resumeGame() },
        onRetry = { restartLevel() },
        onMenu = { returnToMenuFromGame() },
        onNextLevel = { continueAfterWin() },
        onStrike = { inputState.strike = true }
    ).also { view = it }

    private fun pauseGame() {
        if (::appModel.isInitialized && appModel.gameState == GameState.RUNNING) {
            appModel.gameState = GameState.PAUSED
        }
    }

    private fun resumeGame() {
        if (::appModel.isInitialized && appModel.gameState == GameState.PAUSED) {
            appModel.gameState = GameState.RUNNING
        }
    }

    private fun restartLevel() {
        campaignStats.recordSelectedLevel(levelIndex + 1)
        appModel = loadLevel(levelIndex)
    }

    private fun continueAfterWin() {
        if (!::appModel.isInitialized || appModel.gameState != GameState.WON) return
        recordCompletionIfNeeded()
        if (!campaignMode) {
            showMenu()
            return
        }
        if (levelIndex + 1 < levels.size) {
            levelIndex += 1
            campaignStats.recordSelectedLevel(levelIndex + 1)
            appModel = loadLevel(levelIndex)
        } else {
            appModel.gameState = GameState.EXIT
            Gdx.app.exit()
        }
    }

    private fun returnToMenuFromGame() {
        if (::appModel.isInitialized) {
            recordCompletionIfNeeded()
            campaignStats.recordSelectedLevel(levelIndex + 1)
            appModel.gameState = GameState.EXIT
        }
        showMenu()
    }

    private fun showMenu() {
        campaignStats.recordSelectedLevel(levelIndex + 1)
        campaignStats = CampaignStats()
        menuView.refresh(levels, campaignStats)
        listenToMenu()
        screen = AppScreen.MENU
    }

    private enum class AppScreen {
        MENU,
        GAME,
        EDITOR
    }
}

/** Screenshots to take: the level (by part of its name; null for the menu) and the frame numbers. */
data class Capture(val directory: String, val name: String, val level: String?, val frames: Set<Int>)
