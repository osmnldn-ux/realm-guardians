package com.realmguardians.core.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapBuilderTest {
    private val region = RegionDef(
        "test", "region.test", "000000", "water",
        listOf(DecorDef("tree", 1f, false), DecorDef("rock", 1f, true)),
    )

    private fun level(seed: Int = 1) = LevelDef(
        id = "t", nameKey = "t", regionId = "test", width = 25, height = 15, startGold = 300, lives = 20,
        seed = seed, decorDensity = 0.5f, gate = GridPoint(24, 5),
        paths = listOf(PathDef("A", listOf(GridPoint(-1, 10), GridPoint(5, 10), GridPoint(5, 5), GridPoint(24, 5)), false)),
        slots = listOf(GridPoint(3, 8), GridPoint(8, 7)),
        liquids = listOf(LiquidRect(15, 9, 3, 2)),
    )

    @Test
    fun roadMasksAutoTile() {
        val m = MapBuilder.build(level(), region)
        assertEquals(Dir.E or Dir.W, m.road[m.idx(0, 10)])     // open end off the west edge
        assertEquals(Dir.W or Dir.S, m.road[m.idx(5, 10)])     // corner turning down
        assertEquals(Dir.N or Dir.S, m.road[m.idx(5, 7)])      // vertical run
        assertEquals(Dir.N or Dir.E, m.road[m.idx(5, 5)])      // corner turning east
        assertEquals(Dir.W, m.road[m.idx(24, 5)])              // dead-ends under the gate
        assertEquals(-1, m.road[m.idx(10, 10)])
    }

    @Test
    fun validatorRejectsBadMaps() {
        val regions = mapOf("test" to region)
        val good = level()
        val bad = LevelDef(
            id = "bad", nameKey = "bad", regionId = "test", width = 25, height = 15, startGold = 300, lives = 20,
            seed = 1, decorDensity = 0f, gate = GridPoint(24, 5),
            paths = listOf(
                PathDef("A", listOf(GridPoint(-1, 10), GridPoint(5, 5), GridPoint(24, 5)), false), // diagonal
                PathDef("B", listOf(GridPoint(10, 10), GridPoint(24, 5)), true),                    // starts mid-map
            ),
            slots = listOf(GridPoint(3, 8)),
            liquids = emptyList(),
        )
        val goodErrors = LevelValidator.validate(good, regions)
        assertTrue(goodErrors.all { it.contains("build slots") }) // only the slot-count rule fires
        val errors = LevelValidator.validate(bad, regions).joinToString()
        assertTrue(errors, errors.contains("diagonal"))
        assertTrue(errors, errors.contains("must start"))
    }

    @Test
    fun liquidMasksAndReservations() {
        val m = MapBuilder.build(level(), region)
        assertEquals(Dir.E or Dir.N, m.liquid[m.idx(15, 9)])
        assertEquals(Dir.E or Dir.W or Dir.S, m.liquid[m.idx(16, 10)])
        assertTrue(m.reserved[m.idx(3, 8)])
        assertTrue(m.reserved[m.idx(4, 9)]) // slot neighborhood stays clear of decor
    }

    @Test
    fun decorIsDeterministicAndAvoidsReservedCells() {
        val a = MapBuilder.build(level(seed = 9), region)
        val b = MapBuilder.build(level(seed = 9), region)
        assertTrue(a.decor.isNotEmpty())
        assertEquals(a.decor.size, b.decor.size)
        for (i in a.decor.indices) {
            assertEquals(a.decor[i].x, b.decor[i].x, 0f)
            assertEquals(a.decor[i].decorIndex, b.decor[i].decorIndex)
        }
        for (d in a.decor) {
            val cx = (d.x / TILE).toInt()
            val cy = ((d.y + 6f) / TILE).toInt()
            assertFalse("decor on road at $cx,$cy", a.isRoad(cx, cy))
        }
        // Back-to-front order for painter's algorithm.
        for (i in 1 until a.decor.size) assertTrue(a.decor[i - 1].y >= a.decor[i].y)
    }
}
