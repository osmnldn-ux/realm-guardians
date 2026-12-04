package com.realmguardians.core.map

import com.realmguardians.core.util.Rng

/** Neighbor bits used for auto-tiling roads and liquids. N means y+1 (up). */
object Dir {
    const val N = 1
    const val E = 2
    const val S = 4
    const val W = 8
}

/** A scattered decoration, positioned by its bottom-center in world pixels. */
class DecorPlacement(val x: Float, val y: Float, val decorIndex: Int)

/**
 * The built, render-ready map: per-cell layers plus decor. Built once per level by [MapBuilder]
 * from a [LevelDef]; nothing here changes during play.
 */
class TileMap(val level: LevelDef, val region: RegionDef) {
    val width = level.width
    val height = level.height

    /** Ground sprite variant per cell (0..3). */
    val ground = IntArray(width * height)
    /** Road auto-tile mask per cell (0..15), or -1 for no road. */
    val road = IntArray(width * height) { -1 }
    /** Liquid auto-tile mask per cell (0..15), or -1. */
    val liquid = IntArray(width * height) { -1 }
    /** Cells where decor may not be placed. */
    val reserved = BooleanArray(width * height)
    /** Sorted back-to-front (higher y first) so they can be drawn in order. */
    val decor = ArrayList<DecorPlacement>()

    fun idx(x: Int, y: Int) = y * width + x
    fun isRoad(x: Int, y: Int) = level.inBounds(x, y) && road[idx(x, y)] >= 0
    fun isLiquid(x: Int, y: Int) = level.inBounds(x, y) && liquid[idx(x, y)] >= 0

    /** World-space geometry for each path, keyed by path id. */
    val geometry: Map<String, PathGeometry> = level.paths.associate { it.id to PathGeometry.of(it) }

    /** First in-bounds point of each ground path; used to draw enemy spawn markers. */
    fun spawnPoints(): List<GridPoint> = level.paths.filter { !it.flying }.map { p ->
        val a = p.points[0]
        GridPoint(a.x.coerceIn(0, width - 1), a.y.coerceIn(0, height - 1))
    }.distinct()
}

object MapBuilder {
    fun build(level: LevelDef, region: RegionDef): TileMap {
        val m = TileMap(level, region)
        paintRoads(m)
        paintLiquids(m)
        paintGround(m)
        reserveAroundSlotsAndGate(m)
        scatterDecor(m)
        return m
    }

    /** Roads are painted on a grid with a 1-cell margin so roads that leave the map auto-tile as open ends. */
    private fun paintRoads(m: TileMap) {
        val w = m.width + 2
        val h = m.height + 2
        val ext = BooleanArray(w * h)
        for (p in m.level.paths) {
            if (p.flying) continue
            for (i in 0 until p.points.size - 1) {
                val a = p.points[i]
                val b = p.points[i + 1]
                val dx = Integer.signum(b.x - a.x)
                val dy = Integer.signum(b.y - a.y)
                var x = a.x
                var y = a.y
                while (true) {
                    val ex = (x + 1).coerceIn(0, w - 1)
                    val ey = (y + 1).coerceIn(0, h - 1)
                    ext[ey * w + ex] = true
                    if (x == b.x && y == b.y) break
                    x += dx; y += dy
                }
            }
        }
        fun at(x: Int, y: Int) = ext[(y + 1) * w + (x + 1)]
        for (y in 0 until m.height) for (x in 0 until m.width) {
            if (!at(x, y)) continue
            var mask = 0
            if (at(x, y + 1)) mask = mask or Dir.N
            if (at(x + 1, y)) mask = mask or Dir.E
            if (at(x, y - 1)) mask = mask or Dir.S
            if (at(x - 1, y)) mask = mask or Dir.W
            m.road[m.idx(x, y)] = mask
            m.reserved[m.idx(x, y)] = true
        }
    }

    private fun paintLiquids(m: TileMap) {
        fun inLiquid(x: Int, y: Int): Boolean {
            if (!m.level.inBounds(x, y)) {
                // Liquid touching the map edge continues off-map.
                val cx = x.coerceIn(0, m.width - 1)
                val cy = y.coerceIn(0, m.height - 1)
                return m.level.liquids.any { it.contains(cx, cy) }
            }
            return m.level.liquids.any { it.contains(x, y) } && m.road[m.idx(x, y)] < 0
        }
        for (y in 0 until m.height) for (x in 0 until m.width) {
            if (!inLiquid(x, y)) continue
            var mask = 0
            if (inLiquid(x, y + 1)) mask = mask or Dir.N
            if (inLiquid(x + 1, y)) mask = mask or Dir.E
            if (inLiquid(x, y - 1)) mask = mask or Dir.S
            if (inLiquid(x - 1, y)) mask = mask or Dir.W
            m.liquid[m.idx(x, y)] = mask
            m.reserved[m.idx(x, y)] = true
        }
    }

    private fun paintGround(m: TileMap) {
        val rng = Rng(m.level.seed * 31 + 7)
        for (i in m.ground.indices) {
            val r = rng.nextFloat()
            m.ground[i] = when {
                r < 0.62f -> 0
                r < 0.82f -> 1
                r < 0.93f -> 2
                else -> 3
            }
        }
    }

    private fun reserveAroundSlotsAndGate(m: TileMap) {
        fun reserveRadius(c: GridPoint, r: Int) {
            for (y in c.y - r..c.y + r) for (x in c.x - r..c.x + r) {
                if (m.level.inBounds(x, y)) m.reserved[m.idx(x, y)] = true
            }
        }
        m.level.slots.forEach { reserveRadius(it, 1) }
        reserveRadius(m.level.gate, 2)
        m.spawnPoints().forEach { reserveRadius(it, 1) }
    }

    private fun scatterDecor(m: TileMap) {
        val region = m.region
        if (region.decor.isEmpty() || m.level.decorDensity <= 0f) return
        val rng = Rng(m.level.seed * 131 + 17)
        val smallIdx = region.decor.indices.filter { region.decor[it].small }
        for (y in 0 until m.height) for (x in 0 until m.width) {
            if (m.reserved[m.idx(x, y)]) continue
            // Clumpy distribution: dense groves and open clearings.
            val noise = Rng.valueNoise(x.toFloat(), y.toFloat(), 4.5f, m.level.seed)
            val chance = m.level.decorDensity * (0.25f + 1.6f * noise * noise)
            if (rng.nextFloat() >= chance) continue
            val nearRoad = m.isRoad(x + 1, y) || m.isRoad(x - 1, y) || m.isRoad(x, y + 1) || m.isRoad(x, y - 1) ||
                m.isLiquid(x + 1, y) || m.isLiquid(x - 1, y) || m.isLiquid(x, y + 1) || m.isLiquid(x, y - 1)
            val index = if (nearRoad) {
                if (smallIdx.isEmpty()) continue
                smallIdx[rng.nextInt(smallIdx.size)]
            } else pickWeighted(region, rng)
            val jx = rng.range(-6f, 6f)
            val jy = rng.range(-5f, 3f)
            m.decor.add(DecorPlacement(x * TILE + TILE / 2f + jx, y * TILE + 4f + jy, index))
        }
        m.decor.sortByDescending { it.y }
    }

    private fun pickWeighted(region: RegionDef, rng: Rng): Int {
        var r = rng.nextFloat() * region.totalDecorWeight
        for (i in region.decor.indices) {
            r -= region.decor[i].weight
            if (r <= 0f) return i
        }
        return region.decor.lastIndex
    }
}
