package com.realmguardians.core.map

import org.junit.Assert.assertEquals
import org.junit.Test

class PathGeometryTest {
    private val path = PathDef("A", listOf(GridPoint(0, 0), GridPoint(3, 0), GridPoint(3, 2)), false)
    private val geo = PathGeometry.of(path)

    @Test
    fun lengthIsSumOfSegments() {
        assertEquals(5f * TILE, geo.length, 0.001f)
    }

    @Test
    fun sampleWalksAlongCorners() {
        val out = FloatArray(4)
        geo.sample(0f, out)
        assertEquals(16f, out[0], 0.001f); assertEquals(16f, out[1], 0.001f)
        geo.sample(3f * TILE + 16f, out) // just past the corner, heading up
        assertEquals(3 * TILE + 16f, out[0], 0.001f)
        assertEquals(32f, out[1], 0.001f)
        assertEquals(0f, out[2], 0.001f); assertEquals(1f, out[3], 0.001f)
        geo.sample(10_000f, out) // clamped to the end
        assertEquals(2 * TILE + 16f, out[1], 0.001f)
    }

    @Test
    fun distanceToPolyline() {
        assertEquals(TILE.toFloat(), geo.distanceTo(1 * TILE + 16f, 1 * TILE + 16f), 0.001f)
    }
}
