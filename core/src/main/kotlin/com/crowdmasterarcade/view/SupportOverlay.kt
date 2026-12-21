package com.crowdmasterarcade.view

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.TextureRegion
import com.badlogic.gdx.scenes.scene2d.Stage
import com.badlogic.gdx.scenes.scene2d.Touchable
import com.badlogic.gdx.scenes.scene2d.ui.Button
import com.badlogic.gdx.scenes.scene2d.ui.Image
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable
import com.badlogic.gdx.utils.viewport.ExtendViewport
import com.crowdmasterarcade.store.StorePackage

/**
 * The menu's "Buy me a coffee" button, and the QR code it opens. Inside the Microsoft Store package it
 * is absent: the Store allows tips there only through its own commerce.
 */
class SupportOverlay {
    val stage = Stage(ExtendViewport(1280f, 720f))
    private val kit = UiKit()
    private val badge = kit.linear(Texture(Gdx.files.classpath("assets/support/bmc-button.png"), true))
    private val code = kit.linear(Texture(Gdx.files.classpath("assets/support/bmc-qr.png")))
    private val button = Button(TextureRegionDrawable(TextureRegion(badge)))
    private val popup = Table()

    /** False in the Store package. */
    val available: Boolean = !StorePackage.packaged

    val isOpen: Boolean get() = popup.isVisible

    init {
        button.setSize(178f, 178f * badge.height / badge.width)
        button.onClick { open() }
        stage.addActor(button)

        popup.setFillParent(true)
        popup.background = kit.rounded(Color(0f, 0f, 0f, 0.72f))
        popup.touchable = Touchable.enabled
        val card = Table()
        card.background = kit.rounded(Color(0.08f, 0.1f, 0.19f, 1f))
        card.pad(20f, 36f, 22f, 36f)
        val title = Table()
        // The cup is cut from the button's own artwork: the game font has no coffee glyph.
        title.add(Image(TextureRegion(badge, 27, 11, 30, 32))).size(36f, 38f).padRight(10f)
        title.add(kit.label("Buy Me a Coffee", 0.6f, Color(1f, 0.86f, 0.2f, 1f)))
        card.add(title).padBottom(12f).row()
        card.add(Image(code)).size(340f).padBottom(14f).row()
        val link = kit.button("buymeacoffee.com/alfu32", kit.rounded(Color(0.13f, 0.52f, 0.96f, 1f)), 0.36f) {
            Gdx.net.openURI(LINK)
        }
        card.add(link).size(380f, 52f).padBottom(8f).row()
        card.add(kit.button("Close", kit.rounded(Color(0.25f, 0.29f, 0.42f, 1f)), 0.36f) { close() }).size(380f, 46f)
        popup.add(card)
        popup.isVisible = false
        stage.addActor(popup)
    }

    fun open() {
        if (!available) return
        popup.isVisible = true
    }

    fun close() {
        popup.isVisible = false
    }

    fun render() {
        if (!available) return
        stage.viewport.update(Gdx.graphics.width, Gdx.graphics.height, true)
        button.setPosition(
            stage.viewport.worldWidth - 18f - button.width,
            stage.viewport.worldHeight - 20f - button.height
        )
        stage.act(Gdx.graphics.deltaTime)
        stage.draw()
    }

    fun dispose() {
        stage.dispose()
        kit.dispose()
    }

    companion object {
        const val LINK = "https://buymeacoffee.com/alfu32"
    }
}
