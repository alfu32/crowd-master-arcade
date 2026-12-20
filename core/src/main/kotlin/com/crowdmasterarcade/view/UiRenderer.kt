package com.crowdmasterarcade.view

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.NinePatch
import com.badlogic.gdx.graphics.g2d.TextureRegion
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.Stage
import com.badlogic.gdx.scenes.scene2d.Touchable
import com.badlogic.gdx.scenes.scene2d.ui.Image
import com.badlogic.gdx.scenes.scene2d.ui.Label
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.badlogic.gdx.scenes.scene2d.ui.TextButton
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener
import com.badlogic.gdx.scenes.scene2d.utils.NinePatchDrawable
import com.badlogic.gdx.utils.Align
import com.badlogic.gdx.utils.viewport.ExtendViewport
import com.crowdmasterarcade.audio.Quote
import com.crowdmasterarcade.model.AppModel
import com.crowdmasterarcade.model.GameState
import com.crowdmasterarcade.model.Support
import com.crowdmasterarcade.model.UnitClass
import com.crowdmasterarcade.model.WeaponPerk
import com.kotcrab.vis.ui.VisUI

/** The in-game overlay: age and battle, progress, army strength and the end-of-level cards. */
class UiRenderer(
    private val onPause: () -> Unit,
    private val onContinue: () -> Unit,
    private val onRetry: () -> Unit,
    private val onMenu: () -> Unit,
    private val onNextLevel: () -> Unit,
    private val onStrike: () -> Unit
) {
    val stage = Stage(ExtendViewport(1280f, 720f))
    private val font = gameFont().apply { data.setScale(1f) }
    private val textures = mutableListOf<Texture>()
    private val panel = rounded(Color(0.06f, 0.08f, 0.16f, 0.78f))
    private val blue = rounded(Color(0.13f, 0.52f, 0.96f, 1f))
    private val bluePressed = rounded(Color(0.09f, 0.4f, 0.78f, 1f))
    private val slate = rounded(Color(0.25f, 0.29f, 0.42f, 1f))
    private val track = rounded(Color(0f, 0f, 0f, 0.45f))
    private val gold = rounded(Color(1f, 0.76f, 0.18f, 1f))

    private val ageLabel = label(0.34f, Color(1f, 0.8f, 0.3f, 1f))
    private val nameLabel = label(0.42f)
    private val scoreLabel = label(0.34f, Color(0.75f, 0.82f, 0.95f, 1f))
    private val armyLabel = label(0.5f)
    private val statsLabel = label(0.26f, Color(0.82f, 0.88f, 1f, 1f))
    private val perkLabel = label(0.26f, Color(0.82f, 0.62f, 1f, 1f))
    private val bannerTitle = label(0.92f, Color(1f, 0.84f, 0.35f, 1f))
    private val bannerText = label(0.46f)
    private val banner = Table()
    private val army = Table()
    private val progressFill = Image(gold)
    private val pauseButton = button("II", slate, 0.45f, onPause)
    private val dialog = Table()
    private val dialogTitle = label(1f)
    private val dialogText = label(0.4f, Color(0.8f, 0.86f, 1f, 1f))
    private val quoteLabel = label(0.34f, Color(1f, 0.86f, 0.45f, 1f)).apply {
        setWrap(true)
        setAlignment(Align.center)
    }
    private val buttons = Table()
    private var dialogState: GameState? = null
    private val orange = rounded(Color(0.92f, 0.45f, 0.08f, 1f))
    private val strikeButton = button("", orange, 0.4f, onStrike)

    init {
        ensureVisUiLoaded()
        val info = Table()
        info.background = panel
        info.pad(10f, 18f, 12f, 18f)
        info.defaults().left()
        info.add(ageLabel).row()
        info.add(nameLabel).row()
        info.add(scoreLabel)

        army.background = panel
        army.pad(4f, 14f, 6f, 14f)
        army.defaults().left()
        army.add(armyLabel).row()
        army.add(statsLabel).row()
        perkLabel.setWrap(true)
        perkLabel.setAlignment(Align.left)
        army.add(perkLabel).width(640f).height(0f)

        val bar = com.badlogic.gdx.scenes.scene2d.Group()
        val back = Image(track)
        back.setSize(PROGRESS_WIDTH, 14f)
        progressFill.setSize(14f, 14f)
        bar.addActor(back)
        bar.addActor(progressFill)

        val root = Table()
        root.setFillParent(true)
        root.pad(14f)
        root.add(info).left().top()
        root.add(bar).top().padTop(12f).expandX().size(PROGRESS_WIDTH, 14f)
        root.add(pauseButton).right().top().size(64f, 56f).row()
        root.add().expand().colspan(3).row()
        // A row of its own, so that the wide strike button does not widen the pause column.
        val footer = Table()
        footer.add(army).left().bottom().expandX()
        footer.add(strikeButton).right().bottom().size(390f, 84f)
        root.add(footer).colspan(3).growX()
        stage.addActor(root)

        banner.setFillParent(true)
        banner.touchable = Touchable.disabled
        banner.top().padTop(140f)
        banner.add(bannerTitle).row()
        banner.add(bannerText)
        stage.addActor(banner)

        dialog.setFillParent(true)
        val card = Table()
        card.background = panel
        card.pad(26f, 48f, 30f, 48f)
        card.add(dialogTitle).row()
        card.add(dialogText).padBottom(18f).row()
        card.add(quoteLabel).width(520f).height(0f).row()
        card.add(buttons)
        dialog.add(card)
        dialog.isVisible = false
        stage.addActor(dialog)
    }

    fun render(appModel: AppModel) {
        stage.viewport.update(Gdx.graphics.width, Gdx.graphics.height, true)
        val data = appModel.levelData
        val season = data.season?.let { "  ·  ${it.title}" }.orEmpty()
        ageLabel.setText("${appModel.age.title.uppercase()}$season")
        nameLabel.setText(data.name)
        scoreLabel.setText(
            "Level ${data.levelNumber}/${data.totalLevels}  ·  Score ${appModel.scoreData.levelPoints.toInt()}"
        )
        val player = appModel.player
        val specials = player.soldiers.count { it.unitClass != UnitClass.TROOPER }
        armyLabel.setText("${player.soldiers.size}" + if (specials > 0) "  ★$specials".replace("★", "+") else "")
        statsLabel.setText(
            "Fire ${"%.1f".format(player.fireRate)}  ·  Damage ${appModel.runtimeConfig.projectileDamage.toInt()}" +
                "  ·  Armour ${player.soldierHealth.toInt()}  ·  Speed ${"%.1f".format(appModel.runtimeConfig.gameSpeed)}"
        )
        val perks = WeaponPerk.entries.filter { player.perk(it) > 0 }.joinToString("  ·  ") { "${it.title} ${player.perk(it)}" }
        val helpers = Support.entries.filter { appModel.support(it) > 0 }
            .joinToString("  ·  ") { "${appModel.age.supportName(it)} ${appModel.support(it)}" }
        val extras = listOf(perks, helpers).filter { it.isNotEmpty() }.joinToString("  ·  ")
        perkLabel.setText(extras)
        perkLabel.isVisible = extras.isNotEmpty()
        army.getCell(perkLabel).height(if (extras.isEmpty()) 0f else perkLabel.prefHeight)
        army.invalidateHierarchy()

        progressFill.width = 14f + (PROGRESS_WIDTH - 14f) * progress(appModel)
        pauseButton.isVisible = appModel.gameState == GameState.RUNNING
        // The button appears once there is something to call in, or something to call it on.
        val charges = appModel.strikeCharges
        strikeButton.isVisible = appModel.gameState == GameState.RUNNING && appModel.finale == 0f &&
            (charges > 0 || appModel.emplacements.any { it.alive && it.position.z in 0f..40f })
        strikeButton.setText("${appModel.age.strikeName.uppercase()}  x$charges\n[SPACE]")
        strikeButton.color.a = if (charges > 0) 1f else 0.4f

        // The age and battle are announced while the army marches in.
        val intro = appModel.gameState == GameState.RUNNING && appModel.travelled < INTRO_TRAVEL
        banner.isVisible = intro
        if (intro) {
            banner.color.a = ((INTRO_TRAVEL - appModel.travelled) / 4f).coerceIn(0f, 1f)
            bannerTitle.setText(appModel.age.title)
            bannerText.setText(data.name)
        }
        showDialog(appModel)
        stage.act(Gdx.graphics.deltaTime)
        stage.draw()
    }

    /** How far the march has come toward the last boss. */
    private fun progress(appModel: AppModel): Float {
        val farthest = appModel.bosses.filter { it.alive }.maxOfOrNull { it.position.z } ?: return 1f
        val total = appModel.travelled + farthest.coerceAtLeast(0f)
        return if (total <= 0f) 1f else (appModel.travelled / total).coerceIn(0f, 1f)
    }

    private fun showDialog(appModel: AppModel) {
        if (dialogState == appModel.gameState) return
        dialogState = appModel.gameState
        buttons.clearChildren()
        val choices = when (appModel.gameState) {
            GameState.PAUSED -> listOf("Continue" to onContinue, "Restart level" to onRetry, "Back to menu" to onMenu)
            GameState.WON -> listOf("Next battle" to onNextLevel, "Retry" to onRetry, "Return to menu" to onMenu)
            GameState.LOST -> listOf("Retry" to onRetry, "Return to menu" to onMenu)
            else -> emptyList()
        }
        dialog.isVisible = choices.isNotEmpty()
        dialogTitle.setText(
            when (appModel.gameState) {
                GameState.WON -> "Victory!"
                GameState.LOST -> "Defeat"
                else -> "Paused"
            }
        )
        dialogText.setText(appModel.levelData.name)
        val quote = if (appModel.gameState == GameState.WON) {
            Quote.forBattle(appModel.age, appModel.levelData.levelNumber)
        } else null
        quoteLabel.setText(quote?.let { "\"${it.words}\"\n- ${it.speaker}" }.orEmpty())
        (quoteLabel.parent as Table).getCell(quoteLabel).height(if (quote == null) 0f else 150f)
        (quoteLabel.parent as Table).invalidateHierarchy()
        choices.forEachIndexed { index, (text, action) ->
            buttons.add(button(text, if (index == 0) blue else slate, 0.45f, action)).size(360f, 62f).pad(5f).row()
        }
    }

    private fun label(scale: Float, color: Color = Color.WHITE): Label =
        Label("", Label.LabelStyle(font, Color.WHITE)).apply {
            setFontScale(scale)
            this.color = color
            setAlignment(Align.center)
        }

    private fun button(text: String, up: NinePatchDrawable, scale: Float, action: () -> Unit): TextButton {
        val style = TextButton.TextButtonStyle(up, if (up === blue) bluePressed else up, up, font)
        return TextButton(text, style).apply {
            label.setFontScale(scale)
            addListener(object : ChangeListener() {
                override fun changed(event: ChangeEvent, actor: Actor) = action()
            })
        }
    }

    private fun rounded(color: Color): NinePatchDrawable {
        val size = 48
        val radius = 16
        val pixmap = Pixmap(size, size, Pixmap.Format.RGBA8888)
        pixmap.blending = Pixmap.Blending.None
        for (x in 0 until size) {
            for (y in 0 until size) {
                val dx = maxOf(radius - x - 0.5f, x + 0.5f - (size - radius), 0f)
                val dy = maxOf(radius - y - 0.5f, y + 0.5f - (size - radius), 0f)
                val coverage = (radius + 0.5f - kotlin.math.sqrt(dx * dx + dy * dy)).coerceIn(0f, 1f)
                pixmap.drawPixel(x, y, Color.rgba8888(color.r, color.g, color.b, color.a * coverage))
            }
        }
        val texture = Texture(pixmap)
        texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
        pixmap.dispose()
        textures += texture
        val patch = NinePatch(TextureRegion(texture), radius, radius, radius, radius)
        // The patch must not force tiny bars to the corner size.
        return NinePatchDrawable(patch).apply {
            minWidth = 0f
            minHeight = 0f
            leftWidth = 0f; rightWidth = 0f; topHeight = 0f; bottomHeight = 0f
        }
    }

    fun dispose() {
        textures.forEach(Texture::dispose)
        font.region.texture.dispose()
        font.dispose()
        stage.dispose()
    }

    companion object {
        private const val PROGRESS_WIDTH = 420f
        private const val INTRO_TRAVEL = 12f

        fun ensureVisUiLoaded() {
            if (!VisUI.isLoaded()) VisUI.load()
        }
    }
}
