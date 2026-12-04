package com.realmguardians.core.map

/** Logical tile size in world pixels (virtual resolution 800x480 = 25x15 tiles). */
const val TILE = 32

/**
 * Grid coordinates. Origin is the BOTTOM-LEFT tile and y grows upward,
 * matching libGDX world space, so no axis flips happen anywhere in the code.
 */
data class GridPoint(val x: Int, val y: Int) {
    fun centerX() = x * TILE + TILE / 2f
    fun centerY() = y * TILE + TILE / 2f
    fun chebyshev(o: GridPoint) = maxOf(kotlin.math.abs(x - o.x), kotlin.math.abs(y - o.y))
}

/**
 * One enemy route. Ground paths are made of horizontal/vertical segments between
 * the listed points; the first point may sit just outside the map so enemies walk in.
 * Flying paths are free polylines (usually a single straight line) and draw no road.
 */
class PathDef(
    val id: String,
    val points: List<GridPoint>,
    val flying: Boolean,
)

/** A rectangle of liquid terrain (lake, swamp, lava or ice, depending on region). */
class LiquidRect(val x: Int, val y: Int, val w: Int, val h: Int) {
    fun contains(cx: Int, cy: Int) = cx >= x && cx < x + w && cy >= y && cy < y + h
}

/** Immutable level description, parsed from assets/levels/<id>.json. */
class LevelDef(
    val id: String,
    val nameKey: String,
    val regionId: String,
    val width: Int,
    val height: Int,
    val startGold: Int,
    val lives: Int,
    val seed: Int,
    val decorDensity: Float,
    val gate: GridPoint,
    val paths: List<PathDef>,
    val slots: List<GridPoint>,
    val liquids: List<LiquidRect>,
) {
    val worldWidth get() = width * TILE
    val worldHeight get() = height * TILE
    fun inBounds(x: Int, y: Int) = x in 0 until width && y in 0 until height
    fun path(id: String) = paths.first { it.id == id }
}
