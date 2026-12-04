package com.realmguardians.core.map

/**
 * Design-rule checks for level files. Run by unit tests over every level, and by the game in
 * debug builds, so a broken map is caught before anyone plays it.
 */
object LevelValidator {
    const val MIN_SLOTS = 8
    const val MAX_SLOTS = 14
    /** A slot farther than this from every route is useless to the player. */
    const val MAX_SLOT_DISTANCE_TILES = 3.2f

    fun validate(level: LevelDef, regions: Map<String, RegionDef>): List<String> {
        val errors = ArrayList<String>()
        fun err(msg: String) = errors.add("${level.id}: $msg")

        if (level.regionId !in regions) err("unknown region '${level.regionId}'")
        if (level.width !in 25..64 || level.height !in 15..40) err("size ${level.width}x${level.height} out of range (25..64 x 15..40)")
        if (level.startGold !in 100..2000) err("startGold ${level.startGold} out of range")
        if (level.lives !in 1..50) err("lives ${level.lives} out of range")
        if (!level.inBounds(level.gate.x, level.gate.y)) err("gate is outside the map")

        val groundPaths = level.paths.count { !it.flying }
        if (groundPaths == 0) err("needs at least one ground path")
        if (level.paths.size > 3) err("at most 3 paths allowed, found ${level.paths.size}")
        if (level.paths.map { it.id }.toSet().size != level.paths.size) err("duplicate path ids")

        for (p in level.paths) {
            if (p.points.size < 2) { err("path ${p.id} needs 2+ points"); continue }
            if (p.points.last() != level.gate) err("path ${p.id} must end at the gate ${level.gate}")
            val start = p.points.first()
            val onEdge = start.x <= 0 || start.y <= 0 || start.x >= level.width - 1 || start.y >= level.height - 1
            if (!onEdge) err("path ${p.id} must start on or beyond the map edge")
            if (!p.flying) {
                for (i in 0 until p.points.size - 1) {
                    val a = p.points[i]
                    val b = p.points[i + 1]
                    if (a == b) err("path ${p.id} has a zero-length segment at $a")
                    if (a.x != b.x && a.y != b.y) err("path ${p.id} segment $a -> $b is diagonal (ground paths must be straight)")
                }
            }
        }

        val region = regions[level.regionId]
        if (region != null && errors.isEmpty()) {
            val map = MapBuilder.build(level, region)
            val geos = level.paths.filter { !it.flying }.map { map.geometry.getValue(it.id) }
            val seen = HashSet<GridPoint>()
            if (level.slots.size !in MIN_SLOTS..MAX_SLOTS) err("has ${level.slots.size} build slots, expected $MIN_SLOTS..$MAX_SLOTS")
            for (s in level.slots) {
                if (!seen.add(s)) err("duplicate slot $s")
                if (!level.inBounds(s.x, s.y)) { err("slot $s outside map"); continue }
                if (s.y >= level.height - 1) err("slot $s is under the HUD bar (top row)")
                if (map.isRoad(s.x, s.y)) err("slot $s is on a road")
                if (map.isLiquid(s.x, s.y)) err("slot $s is on ${region.liquid}")
                if (s.chebyshev(level.gate) <= 1) err("slot $s overlaps the gate")
                val near = geos.minOfOrNull { it.distanceTo(s.centerX(), s.centerY()) } ?: Float.MAX_VALUE
                if (near > MAX_SLOT_DISTANCE_TILES * TILE) err("slot $s is too far from any path")
            }
            val list = level.slots
            for (i in list.indices) for (j in i + 1 until list.size) {
                if (list[i].chebyshev(list[j]) < 2) err("slots ${list[i]} and ${list[j]} overlap (need 1 tile gap)")
            }
        }
        return errors
    }
}
