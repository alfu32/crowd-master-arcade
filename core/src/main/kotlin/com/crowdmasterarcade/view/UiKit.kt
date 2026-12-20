package com.crowdmasterarcade.view

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.NinePatch
import com.badlogic.gdx.graphics.g2d.TextureRegion
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.ui.Label
import com.badlogic.gdx.scenes.scene2d.ui.TextButton
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener
import com.badlogic.gdx.scenes.scene2d.utils.NinePatchDrawable
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable
import com.badlogic.gdx.utils.Align
import com.badlogic.gdx.utils.Disposable

/** The rounded panels, text and buttons the menu screens are made of. */
class UiKit : Disposable {
    private val font = gameFont()
    private val textures = mutableListOf<Texture>()

    fun rounded(color: Color): NinePatchDrawable {
        val size = 48
        val radius = 14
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
        val texture = linear(Texture(pixmap))
        pixmap.dispose()
        return NinePatchDrawable(NinePatch(TextureRegion(texture), radius, radius, radius, radius)).apply {
            minWidth = 0f
            minHeight = 0f
            leftWidth = 0f; rightWidth = 0f; topHeight = 0f; bottomHeight = 0f
        }
    }

    fun solid(color: Color): TextureRegionDrawable {
        val pixmap = Pixmap(1, 1, Pixmap.Format.RGBA8888)
        pixmap.blending = Pixmap.Blending.None
        pixmap.drawPixel(0, 0, Color.rgba8888(color))
        val texture = linear(Texture(pixmap))
        pixmap.dispose()
        return TextureRegionDrawable(TextureRegion(texture))
    }

    /** A texture filtered for scaling, disposed with the kit. */
    fun linear(texture: Texture): Texture {
        texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
        textures += texture
        return texture
    }

    fun label(text: String, scale: Float, color: Color = Color.WHITE, align: Int = Align.left): Label =
        Label(text, Label.LabelStyle(font, Color.WHITE)).apply {
            setFontScale(scale)
            this.color = color.cpy()
            setAlignment(align)
        }

    fun button(text: String, up: NinePatchDrawable, scale: Float, action: () -> Unit): TextButton =
        TextButton(text, TextButton.TextButtonStyle(up, up, up, font)).apply {
            label.setFontScale(scale)
            onClick(action)
        }

    override fun dispose() {
        textures.forEach(Texture::dispose)
        font.region.texture.dispose()
        font.dispose()
    }
}

fun Actor.onClick(action: () -> Unit) {
    addListener(object : ChangeListener() {
        override fun changed(event: ChangeEvent, actor: Actor) = action()
    })
}
