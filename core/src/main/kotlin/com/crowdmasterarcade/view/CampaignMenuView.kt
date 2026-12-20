package com.crowdmasterarcade.view

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.Stage
import com.badlogic.gdx.scenes.scene2d.InputEvent
import com.badlogic.gdx.scenes.scene2d.InputListener
import com.badlogic.gdx.scenes.scene2d.ui.Button
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.badlogic.gdx.scenes.scene2d.utils.Drawable
import com.badlogic.gdx.utils.viewport.ExtendViewport
import com.crowdmasterarcade.model.CampaignStats
import com.crowdmasterarcade.model.LevelDefinition
import com.kotcrab.vis.ui.widget.VisDialog

class CampaignMenuView(
    private var levels: List<LevelDefinition>,
    private var stats: CampaignStats,
    initialSelection: Int,
    private val onPlay: (Int) -> Unit,
    private val onTest: (Int) -> Unit,
    private val onEdit: (Int) -> Unit,
    private val onCreate: () -> Unit,
    private val onDelete: (Int) -> Unit,
    private val onResetHome: () -> Unit,
    private val onExit: () -> Unit,
    private val onToggleMusic: () -> Unit,
    private val onToggleSound: () -> Unit
) {
    val stage = Stage(ExtendViewport(1280f, 720f))
    private val kit = UiKit()
    private val panel = kit.rounded(Color(0.05f, 0.07f, 0.15f, 0.84f))
    private val card = kit.rounded(Color(0.18f, 0.22f, 0.36f, 0.92f))
    private val chosen = kit.rounded(Color(0.13f, 0.52f, 0.96f, 1f))
    private val go = kit.rounded(Color(0.14f, 0.68f, 0.32f, 1f))
    private val shut = kit.rounded(Color(0.13f, 0.14f, 0.2f, 0.85f))
    private val campaigns = Table()
    private val battles = Table()
    private val campaignScroll = scroller(campaigns)
    private val battleScroll = scroller(battles)
    private val heading = kit.label("", 0.48f)
    private val subheading = kit.label("", 0.3f, Color(1f, 0.8f, 0.3f, 1f))
    private val progress = kit.label("", 0.32f, Color(0.75f, 0.82f, 0.95f, 1f))
    private val play = kit.button("PLAY", go, 0.85f) { activatePlay() }
    private val musicButton = kit.button("Music on", shut, 0.3f) { onToggleMusic() }
    private val soundButton = kit.button("Sound on", shut, 0.3f) { onToggleSound() }
    private val statusLabel = kit.label("", 0.32f, Color(1f, 0.6f, 0.45f, 1f))

    var selectedIndex = initialSelection.coerceIn(0, (levels.size - 1).coerceAtLeast(0))
        private set

    init {
        UiRenderer.ensureVisUiLoaded()
        build()
        buildRows()
    }

    fun refresh(levels: List<LevelDefinition>, stats: CampaignStats) {
        this.levels = levels
        this.stats = stats
        selectedIndex = selectedIndex.coerceIn(0, (levels.size - 1).coerceAtLeast(0))
        buildRows()
    }

    fun render() {
        stage.viewport.update(Gdx.graphics.width, Gdx.graphics.height, true)
        stage.act(Gdx.graphics.deltaTime)
        stage.draw()
    }

    fun showAudio(music: Boolean, sound: Boolean) {
        musicButton.setText(if (music) "Music on" else "Music off")
        soundButton.setText(if (sound) "Sound on" else "Sound off")
    }

    fun moveSelection(delta: Int) {
        if (levels.isEmpty()) return
        select((selectedIndex + delta).coerceIn(0, levels.lastIndex))
    }

    fun activatePlay() {
        if (selectedLevelAccessible()) onPlay(selectedIndex) else statusLabel.setText("Win the battle before it first")
    }

    fun activateTest() {
        if (levels.isNotEmpty()) onTest(selectedIndex)
    }

    fun dispose() {
        stage.dispose()
        kit.dispose()
    }

    private fun build() {
        val root = Table()
        root.setFillParent(true)
        // The battle behind is scenery: veiled so it does not read as a game in progress.
        root.background = kit.solid(Color(0f, 0f, 0f, 0.55f))
        root.pad(18f)

        val title = Table()
        title.background = panel
        title.pad(8f, 22f, 10f, 22f)
        title.add(kit.label("CROWD MASTER ARCADE", 0.82f, Color(1f, 0.82f, 0.25f, 1f))).left().row()
        title.add(progress).left()
        root.add(title).left().top().colspan(3).padBottom(14f).row()

        val left = Table()
        left.background = panel
        left.pad(12f)
        left.add(kit.label("CAMPAIGNS", 0.34f, Color(0.75f, 0.82f, 0.95f, 1f))).left().padBottom(8f).row()
        left.add(campaignScroll).grow()

        val right = Table()
        right.background = panel
        right.pad(12f)
        right.add(subheading).left().row()
        right.add(heading).left().width(376f).padBottom(8f).row()
        heading.setEllipsis(true)
        right.add(battleScroll).grow().row()
        right.add(play).growX().height(84f).padTop(10f)

        root.add(left).width(360f).growY()
        root.add().grow()
        root.add(right).width(400f).growY().row()

        val tools = Table()
        tools.defaults().height(40f).padRight(8f)
        listOf<Pair<String, () -> Unit>>(
            "Test" to { activateTest() },
            "Edit" to { if (levels.isNotEmpty()) onEdit(selectedIndex) },
            "Create" to onCreate,
            "Delete" to { confirmDelete() },
            "Reset data" to { confirmReset() },
            "Exit" to onExit
        ).forEach { (text, action) -> tools.add(kit.button(text, shut, 0.3f, action)).width(if (text.length > 6) 138f else 90f) }
        tools.add(musicButton).width(138f)
        tools.add(soundButton).width(138f)
        tools.add(statusLabel).left().padLeft(10f)
        root.add(tools).left().colspan(3).padTop(12f)
        stage.addActor(root)
    }

    private fun scroller(content: Table): ScrollPane {
        val pane = ScrollPane(content)
        pane.setScrollingDisabled(true, false)
        pane.setOverscroll(false, false)
        // The wheel works on whichever list the pointer is over.
        pane.addListener(object : InputListener() {
            override fun enter(event: InputEvent, x: Float, y: Float, pointer: Int, fromActor: Actor?) {
                stage.scrollFocus = pane
            }
        })
        return pane
    }

    private fun select(index: Int) {
        selectedIndex = index
        statusLabel.setText("")
        buildRows()
    }

    private fun won(index: Int) = stats.recordForLevel(index + 1)?.won == true

    private fun buildRows() {
        campaigns.clearChildren()
        battles.clearChildren()
        campaigns.top()
        battles.top()
        val groups = levels.indices.groupBy { campaignTitle(levels[it]) }
        val current = levels.getOrNull(selectedIndex)?.let(::campaignTitle)
        progress.setText("${levels.indices.count(::won)} of ${levels.size} battles won")
        var campaignRow: Actor? = null
        groups.forEach { (title, members) ->
            val level = levels[members.first()]
            val name = level.campaign ?: title
            val open = members.any(::isAccessible)
            val row = entry(
                if (title == current) chosen else if (open) card else shut,
                name,
                listOfNotNull(level.age?.title, "${members.count(::won)}/${members.size}").joinToString("  ·  "),
                open
            )
            row.onClick { select(members.firstOrNull { isAccessible(it) && !won(it) } ?: members.first()) }
            campaigns.add(row).growX().height(62f).padBottom(6f).row()
            if (title == current) campaignRow = row
        }
        var battleRow: Actor? = null
        groups[current].orEmpty().forEach { index ->
            val level = levels[index]
            val record = stats.recordForLevel(index + 1)
            val possible = record?.possiblePoints ?: 0f
            val best = if (possible > 0f) " - best ${(record!!.playerPoints / possible * 100f).toInt()}%" else ""
            val open = isAccessible(index)
            val state = if (won(index)) "Victory$best" else if (open) "Ready$best" else "Locked"
            val row = entry(
                if (index == selectedIndex) chosen else if (open) card else shut,
                level.name.substringAfter(": "),
                "Level ${index + 1}  ·  $state",
                open
            )
            row.onClick { select(index) }
            battles.add(row).growX().height(62f).padBottom(6f).row()
            if (index == selectedIndex) battleRow = row
        }
        val level = levels.getOrNull(selectedIndex)
        heading.setText(level?.campaign ?: level?.name.orEmpty())
        subheading.setText(listOfNotNull(level?.age?.title?.uppercase(), level?.season?.title).joinToString("  ·  "))
        play.color.a = if (selectedLevelAccessible()) 1f else 0.4f
        listOf(campaignScroll to campaignRow, battleScroll to battleRow).forEach { (pane, row) ->
            pane.validate()
            if (row != null) pane.scrollTo(0f, row.y, row.width, row.height)
        }
    }

    private fun entry(background: Drawable, title: String, detail: String, open: Boolean): Button {
        val button = Button(background)
        button.pad(6f, 14f, 6f, 14f)
        val name = kit.label(title, 0.34f, if (open) Color.WHITE else Color(0.55f, 0.58f, 0.68f, 1f))
        name.setEllipsis(true)
        button.add(name).left().expandX().width(300f).row()
        button.add(kit.label(detail, 0.26f, Color(0.78f, 0.86f, 1f, if (open) 0.95f else 0.55f))).left()
        return button
    }

    /** Age campaigns are kept apart by age, so the list reads as the march through history. */
    private fun campaignTitle(level: LevelDefinition): String {
        val campaign = level.campaign ?: return "My levels"
        val age = level.age
        val sideCampaign = campaign.endsWith(" Campaign") || campaign == "The Gauntlet" || campaign == "My levels"
        return if (age == null || sideCampaign) campaign else "${age.title}  -  $campaign"
    }

    private fun selectedLevelAccessible(): Boolean =
        levels.isNotEmpty() && isAccessible(selectedIndex)

    private fun isAccessible(index: Int): Boolean =
        index == 0 || levels[index].unlocked || stats.recordForLevel(index)?.won == true ||
            stats.recordForLevel(index + 1)?.won == true

    private fun confirmReset() {
        object : VisDialog("Reset Data Home") {
            init {
                text("Delete .crowdmaster and recreate it from packaged assets?")
                button("Cancel")
                button("Reset", true)
            }

            override fun result(obj: Any?) {
                if (obj == true) onResetHome()
            }
        }.show(stage)
    }

    private fun confirmDelete() {
        object : VisDialog("Delete Level") {
            init {
                text("Delete selected level file?")
                button("Cancel")
                button("Delete", true)
            }

            override fun result(obj: Any?) {
                if (obj == true) onDelete(selectedIndex)
            }
        }.show(stage)
    }
}
