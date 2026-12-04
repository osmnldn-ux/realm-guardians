package com.realmguardians.services

import com.badlogic.gdx.assets.AssetManager
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.TextureAtlas
import com.badlogic.gdx.utils.Disposable

/** Loads and owns textures and fonts. Everything game-side comes from one atlas (one texture bind). */
class Assets : Disposable {
    private val manager = AssetManager()

    /** Placeholder UI font until the localized pixel fonts arrive in milestone (g). */
    val font: BitmapFont = BitmapFont().apply { setUseIntegerPositions(true) }

    val atlas: TextureAtlas get() = manager.get(ATLAS, TextureAtlas::class.java)

    fun queue() {
        manager.load(ATLAS, TextureAtlas::class.java)
    }

    /** Loads a slice of work; returns true when everything is loaded. */
    fun update(): Boolean = manager.update(16)
    val progress: Float get() = manager.progress

    /** Atlas region lookup that fails loudly with the missing name (no silent blank sprites). */
    fun region(name: String, index: Int = -1): TextureAtlas.AtlasRegion =
        (if (index < 0) atlas.findRegion(name) else atlas.findRegion(name, index))
            ?: throw IllegalStateException("Missing sprite '$name'${if (index >= 0) " #$index" else ""} in $ATLAS")

    override fun dispose() {
        manager.dispose()
        font.dispose()
    }

    companion object {
        const val ATLAS = "gfx/game.atlas"
    }
}
