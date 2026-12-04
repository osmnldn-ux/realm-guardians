package com.realmguardians.gfx

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.OrthographicCamera
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.g2d.SpriteCache
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.utils.Disposable
import com.realmguardians.core.map.TILE
import com.realmguardians.core.map.TileMap
import com.realmguardians.services.Assets
import kotlin.math.sin

/**
 * Draws a [TileMap]. All static art (tiles, pads, decor, gate) is baked once into a SpriteCache,
 * so a full map costs one draw call per frame; only animated overlays go through the SpriteBatch.
 * Draw order matches tools/artgen/render_preview.py.
 */
class MapRenderer(private val map: TileMap, assets: Assets) : Disposable {
    val skyColor: Color = Color.valueOf(map.region.skyColor)

    private val pad = assets.region("common/pad")
    private val padGlow = assets.region("common/pad_glow")
    private val pixel = assets.region("common/pixel")
    private val cache: SpriteCache
    private val cacheId: Int

    init {
        val region = map.region
        val ground = Array(4) { assets.region(region.groundRegion(), it) }
        val road = Array(16) { assets.region(region.roadRegion(), it) }
        val liquid = Array(16) { assets.region(region.liquidRegion(), it) }
        val decor = region.decor.map { assets.region(region.decorRegion(it.name)) }
        val gate = assets.region("common/gate")
        val spawn = assets.region("common/spawn")

        val sprites = map.width * map.height + map.level.slots.size + map.decor.size + 8
        require(sprites <= MAX_CACHE) { "Map ${map.level.id} too large for one SpriteCache ($sprites)" }
        cache = SpriteCache(sprites, true)
        cache.beginCache()
        for (y in 0 until map.height) for (x in 0 until map.width) {
            val i = map.idx(x, y)
            val px = (x * TILE).toFloat()
            val py = (y * TILE).toFloat()
            // Road and liquid tiles are fully opaque (their borders include ground), so skip ground under them.
            when {
                map.road[i] >= 0 -> cache.add(road[map.road[i]], px, py)
                map.liquid[i] >= 0 -> cache.add(liquid[map.liquid[i]], px, py)
                else -> cache.add(ground[map.ground[i]], px, py)
            }
        }
        for (s in map.level.slots) {
            cache.add(pad, s.centerX() - pad.regionWidth / 2f, s.centerY() - pad.regionHeight / 2f)
        }
        for (s in map.spawnPoints()) {
            val x = (s.centerX() - spawn.regionWidth / 2f).coerceIn(0f, map.level.worldWidth - spawn.regionWidth.toFloat())
            val y = minOf(s.y * TILE + 2f, map.level.worldHeight - spawn.regionHeight.toFloat())
            cache.add(spawn, x, y)
        }
        // Painter's algorithm: decor is pre-sorted back-to-front; the gate is merged in by its y.
        val gateY = map.level.gate.y * TILE - 6f
        val gateX = map.level.gate.centerX()
            .coerceIn(gate.regionWidth / 2f, map.level.worldWidth - gate.regionWidth / 2f) - gate.regionWidth / 2f
        var gateDrawn = false
        for (d in map.decor) {
            if (!gateDrawn && d.y < gateY) { cache.add(gate, gateX, gateY); gateDrawn = true }
            val r = decor[d.decorIndex]
            cache.add(r, d.x - r.regionWidth / 2f, d.y)
        }
        if (!gateDrawn) cache.add(gate, gateX, gateY)
        cacheId = cache.endCache()
    }

    /** Static layers. Call outside any SpriteBatch begin/end. */
    fun drawStatic(camera: OrthographicCamera) {
        cache.projectionMatrix = camera.combined
        cache.begin()
        cache.draw(cacheId)
        cache.end()
    }

    /** Animated build-pad glow; the selected pad pulses brighter. Call inside batch.begin(). */
    fun drawPads(batch: SpriteBatch, time: Float, selectedSlot: Int) {
        val slots = map.level.slots
        for (i in slots.indices) {
            val s = slots[i]
            val selected = i == selectedSlot
            val a = if (selected) 0.75f + 0.25f * sin(time * 8f) else 0.45f + 0.35f * sin(time * 2.6f + i * 0.9f)
            batch.setColor(1f, 1f, 1f, a.coerceIn(0f, 1f))
            val scale = if (selected) 1.12f else 1f
            val w = padGlow.regionWidth * scale
            val h = padGlow.regionHeight * scale
            batch.draw(padGlow, s.centerX() - w / 2f, s.centerY() - h / 2f, w, h)
        }
        batch.setColor(Color.WHITE)
    }

    /** Debug view of enemy routes (red/blue/yellow) and path points. */
    fun drawPathsDebug(shapes: ShapeRenderer) {
        val colors = arrayOf(Color.RED, Color.CYAN, Color.YELLOW)
        var k = 0
        for (p in map.level.paths) {
            val g = map.geometry.getValue(p.id)
            shapes.color = colors[k++ % colors.size]
            for (i in 0 until g.count - 1) shapes.rectLine(g.xs[i], g.ys[i], g.xs[i + 1], g.ys[i + 1], 2f)
        }
    }

    /** Solid rectangle using the atlas' white pixel (keeps everything in one texture). */
    fun fillRect(batch: SpriteBatch, x: Float, y: Float, w: Float, h: Float, color: Color) {
        batch.color = color
        batch.draw(pixel, x, y, w, h)
        batch.color = Color.WHITE
    }

    override fun dispose() = cache.dispose()

    companion object {
        /** SpriteCache with indices addresses at most 8191 sprites. */
        const val MAX_CACHE = 8191
    }
}
