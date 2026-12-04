package com.realmguardians.gfx

import com.badlogic.gdx.graphics.OrthographicCamera
import com.badlogic.gdx.input.GestureDetector
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.utils.viewport.Viewport

/**
 * Drag to pan, pinch (or mouse wheel) to zoom, clamped so the view never leaves the map.
 * The most zoomed-out view is the largest one that still fills the screen, so wide phones
 * never show empty borders; small maps simply scroll a little.
 */
class CameraController(
    private val camera: OrthographicCamera,
    private val viewport: Viewport,
    private val mapWidth: Float,
    private val mapHeight: Float,
) : GestureDetector.GestureAdapter() {

    /** Called for taps that the screen's UI did not consume: (screenX, screenY, worldX, worldY). */
    var onTap: ((Float, Float, Float, Float) -> Unit)? = null
    var onLongPress: (() -> Unit)? = null

    private val minZoom = 0.55f
    private var maxZoom = 1f
    private var pinchStartZoom = -1f
    private val tmp = Vector2()

    /** Call after every viewport.update(). */
    fun onResize() {
        maxZoom = maxOf(minZoom, minOf(mapWidth / viewport.worldWidth, mapHeight / viewport.worldHeight))
        camera.zoom = maxZoom
        clamp()
    }

    fun centerOn(x: Float, y: Float) {
        camera.position.set(x, y, 0f)
        clamp()
    }

    fun zoomBy(factor: Float) {
        camera.zoom = (camera.zoom * factor).coerceIn(minZoom, maxZoom)
        clamp()
    }

    private fun clamp() {
        val halfW = viewport.worldWidth * camera.zoom / 2f
        val halfH = viewport.worldHeight * camera.zoom / 2f
        camera.position.x = if (mapWidth <= halfW * 2f) mapWidth / 2f else camera.position.x.coerceIn(halfW, mapWidth - halfW)
        camera.position.y = if (mapHeight <= halfH * 2f) mapHeight / 2f else camera.position.y.coerceIn(halfH, mapHeight - halfH)
        camera.update()
    }

    override fun pan(x: Float, y: Float, deltaX: Float, deltaY: Float): Boolean {
        val k = viewport.worldWidth / viewport.screenWidth * camera.zoom
        camera.position.x -= deltaX * k
        camera.position.y += deltaY * k // screen y grows downward
        clamp()
        return true
    }

    override fun zoom(initialDistance: Float, distance: Float): Boolean {
        if (pinchStartZoom < 0f) pinchStartZoom = camera.zoom
        camera.zoom = (pinchStartZoom * initialDistance / distance).coerceIn(minZoom, maxZoom)
        clamp()
        return true
    }

    override fun pinchStop() {
        pinchStartZoom = -1f
    }

    override fun tap(x: Float, y: Float, count: Int, button: Int): Boolean {
        val cb = onTap ?: return false
        viewport.unproject(tmp.set(x, y))
        cb(x, y, tmp.x, tmp.y)
        return true
    }

    override fun longPress(x: Float, y: Float): Boolean {
        onLongPress?.invoke() ?: return false
        return true
    }
}
