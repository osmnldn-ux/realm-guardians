package com.realmguardians.screens

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.InputMultiplexer
import com.badlogic.gdx.ScreenAdapter
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.OrthographicCamera
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.input.GestureDetector
import com.badlogic.gdx.math.Rectangle
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.utils.ScreenUtils
import com.badlogic.gdx.utils.viewport.ExtendViewport
import com.realmguardians.RealmGuardiansGame
import com.realmguardians.RealmGuardiansGame.Companion.MAX_DELTA
import com.realmguardians.RealmGuardiansGame.Companion.VIRTUAL_HEIGHT
import com.realmguardians.RealmGuardiansGame.Companion.VIRTUAL_WIDTH
import com.realmguardians.core.map.MapBuilder
import com.realmguardians.core.map.TILE
import com.realmguardians.core.map.TileMap
import com.realmguardians.gfx.CameraController
import com.realmguardians.gfx.MapRenderer

/**
 * Milestone (a) screen: loads a level, renders it, and exercises camera pan/zoom and slot picking.
 * Milestone (b) grows this into the battle screen (enemies, waves); (e) adds the real HUD.
 */
class MapPreviewScreen(private val game: RealmGuardiansGame, private val levelIndex: Int) : ScreenAdapter() {
    private val levelDef = game.levels.level(game.levels.index.entries[levelIndex].id)
    private val map: TileMap = MapBuilder.build(levelDef, game.levels.region(levelDef.regionId))
    private val renderer = MapRenderer(map, game.assets)

    private val worldCamera = OrthographicCamera()
    private val worldViewport = ExtendViewport(VIRTUAL_WIDTH, VIRTUAL_HEIGHT, worldCamera)
    private val uiViewport = ExtendViewport(VIRTUAL_WIDTH, VIRTUAL_HEIGHT)
    private val controller = CameraController(worldCamera, worldViewport, levelDef.worldWidth.toFloat(), levelDef.worldHeight.toFloat())
    private val shapes = ShapeRenderer()

    private var time = 0f
    private var selectedSlot = -1
    private var showPaths = false
    private var paused = false

    // UI buttons in UI-viewport units; 64 units is comfortably above 48dp on phones.
    private val prevButton = Rectangle()
    private val nextButton = Rectangle()
    private val tmp = Vector2()
    private val panelColor = Color(0f, 0f, 0f, 0.45f)
    private val buttonColor = Color(0.1f, 0.1f, 0.14f, 0.7f)

    override fun show() {
        controller.onTap = { sx, sy, wx, wy -> handleTap(sx, sy, wx, wy) }
        controller.onLongPress = { if (game.debug) showPaths = !showPaths }
        Gdx.input.inputProcessor = InputMultiplexer(KeyInput(), GestureDetector(controller), WheelInput())
    }

    override fun hide() {
        Gdx.input.inputProcessor = null
    }

    private fun handleTap(sx: Float, sy: Float, wx: Float, wy: Float) {
        uiViewport.unproject(tmp.set(sx, sy))
        when {
            prevButton.contains(tmp) -> { game.openLevel(levelIndex - 1); return }
            nextButton.contains(tmp) -> { game.openLevel(levelIndex + 1); return }
        }
        // Generous hit area: a slot is picked if the tap lands within ~0.8 tile of its center.
        var best = -1
        var bestD = (TILE * 0.8f) * (TILE * 0.8f)
        levelDef.slots.forEachIndexed { i, s ->
            val dx = s.centerX() - wx
            val dy = s.centerY() - wy
            val d = dx * dx + dy * dy
            if (d < bestD) { bestD = d; best = i }
        }
        selectedSlot = if (best == selectedSlot) -1 else best
        if (best >= 0) Gdx.input.vibrate(15)
    }

    override fun render(delta: Float) {
        if (!paused) time += minOf(delta, MAX_DELTA)
        val sky = renderer.skyColor
        ScreenUtils.clear(sky.r, sky.g, sky.b, 1f)

        worldViewport.apply()
        renderer.drawStatic(worldCamera)
        val batch = game.batch
        batch.projectionMatrix = worldCamera.combined
        batch.begin()
        renderer.drawPads(batch, time, selectedSlot)
        batch.end()

        if (showPaths) {
            shapes.projectionMatrix = worldCamera.combined
            shapes.begin(ShapeRenderer.ShapeType.Filled)
            renderer.drawPathsDebug(shapes)
            shapes.end()
        }
        drawUi()
    }

    private fun drawUi() {
        uiViewport.apply()
        val batch = game.batch
        val font = game.assets.font
        val w = uiViewport.worldWidth
        val h = uiViewport.worldHeight
        // Keep UI clear of notches / rounded corners.
        val k = w / Gdx.graphics.width
        val left = Gdx.graphics.safeInsetLeft * k + 8f
        val right = w - Gdx.graphics.safeInsetRight * k - 8f

        prevButton.set(left, 8f, 64f, 64f)
        nextButton.set(right - 64f, 8f, 64f, 64f)

        batch.projectionMatrix = uiViewport.camera.combined
        batch.begin()
        renderer.fillRect(batch, 0f, h - 30f, w, 30f, panelColor)
        renderer.fillRect(batch, prevButton.x, prevButton.y, prevButton.width, prevButton.height, buttonColor)
        renderer.fillRect(batch, nextButton.x, nextButton.y, nextButton.width, nextButton.height, buttonColor)
        font.color = Color.WHITE
        font.draw(batch, "<", prevButton.x + 27f, prevButton.y + 40f)
        font.draw(batch, ">", nextButton.x + 27f, nextButton.y + 40f)
        val e = game.levels.index.entries[levelIndex]
        font.draw(batch, "${levelIndex + 1}/${game.levels.index.entries.size}  ${e.id}  [${levelDef.regionId}]  " +
            "gold ${levelDef.startGold}  lives ${levelDef.lives}  slots ${levelDef.slots.size}", left + 4f, h - 9f)
        if (selectedSlot >= 0) {
            val s = levelDef.slots[selectedSlot]
            font.draw(batch, "Build slot ${selectedSlot + 1} (${s.x},${s.y})", left + 80f, 34f)
        }
        if (game.debug) {
            font.draw(batch, "${Gdx.graphics.framesPerSecond} fps", right - 70f, h - 9f)
        }
        batch.end()
    }

    override fun resize(width: Int, height: Int) {
        worldViewport.update(width, height, false)
        uiViewport.update(width, height, true)
        controller.onResize()
        if (!centered) {
            centered = true
            controller.centerOn(levelDef.worldWidth / 2f, levelDef.worldHeight / 2f)
        }
    }

    private var centered = false

    override fun pause() { paused = true }
    override fun resume() { paused = false }

    override fun dispose() {
        renderer.dispose()
        shapes.dispose()
    }

    private inner class KeyInput : InputAdapter() {
        override fun keyDown(keycode: Int): Boolean = when (keycode) {
            Input.Keys.BACK, Input.Keys.ESCAPE -> { Gdx.app.exit(); true }
            Input.Keys.LEFT -> { game.openLevel(levelIndex - 1); true }
            Input.Keys.RIGHT -> { game.openLevel(levelIndex + 1); true }
            Input.Keys.D -> { if (game.debug) showPaths = !showPaths; true }
            else -> false
        }
    }

    private inner class WheelInput : InputAdapter() {
        override fun scrolled(amountX: Float, amountY: Float): Boolean {
            controller.zoomBy(if (amountY > 0) 1.1f else 1f / 1.1f)
            return true
        }
    }
}
