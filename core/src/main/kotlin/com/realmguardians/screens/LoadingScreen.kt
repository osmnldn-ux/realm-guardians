package com.realmguardians.screens

import com.badlogic.gdx.ScreenAdapter
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.utils.ScreenUtils
import com.badlogic.gdx.utils.viewport.FitViewport
import com.realmguardians.RealmGuardiansGame
import com.realmguardians.RealmGuardiansGame.Companion.VIRTUAL_HEIGHT
import com.realmguardians.RealmGuardiansGame.Companion.VIRTUAL_WIDTH

/** Loads the atlas in small slices so the first frame appears immediately (fast cold start). */
class LoadingScreen(private val game: RealmGuardiansGame, private val onDone: () -> Unit) : ScreenAdapter() {
    private val viewport = FitViewport(VIRTUAL_WIDTH, VIRTUAL_HEIGHT)
    private val shapes = ShapeRenderer()
    private var shown = 0f
    private var finished = false

    override fun show() {
        game.assets.queue()
    }

    override fun render(delta: Float) {
        val loaded = game.assets.update()
        shown += (game.assets.progress - shown) * 0.3f
        ScreenUtils.clear(0.06f, 0.07f, 0.10f, 1f)
        viewport.apply()
        shapes.projectionMatrix = viewport.camera.combined
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.setColor(0.18f, 0.2f, 0.26f, 1f)
        shapes.rect(250f, 200f, 300f, 14f)
        shapes.setColor(0.96f, 0.82f, 0.35f, 1f)
        shapes.rect(252f, 202f, 296f * shown, 10f)
        shapes.end()
        if (loaded && !finished) {
            finished = true
            onDone() // replaces and disposes this screen
        }
    }

    override fun resize(width: Int, height: Int) = viewport.update(width, height, true)

    override fun dispose() = shapes.dispose()
}
