package com.realmguardians.core.map

import kotlin.math.sqrt

/**
 * World-space polyline through tile centers, with cumulative lengths so movers can be
 * placed by "distance travelled". Sampling writes into caller-owned arrays: no allocation
 * in the game loop.
 */
class PathGeometry(val xs: FloatArray, val ys: FloatArray) {
    val count = xs.size
    /** cum[i] = distance from point 0 to point i. */
    val cum = FloatArray(count)
    val length: Float

    init {
        require(count >= 2) { "A path needs at least 2 points" }
        for (i in 1 until count) {
            val dx = xs[i] - xs[i - 1]
            val dy = ys[i] - ys[i - 1]
            cum[i] = cum[i - 1] + sqrt(dx * dx + dy * dy)
        }
        length = cum[count - 1]
    }

    /** Segment index containing [distance] (binary search, clamped). */
    fun segmentAt(distance: Float): Int {
        if (distance <= 0f) return 0
        if (distance >= length) return count - 2
        var lo = 0
        var hi = count - 1
        while (hi - lo > 1) {
            val mid = (lo + hi) ushr 1
            if (cum[mid] <= distance) lo = mid else hi = mid
        }
        return lo
    }

    /**
     * Writes position (out[0], out[1]) and unit direction (out[2], out[3]) at [distance].
     * Returns the segment index; callers may pass it back as a hint later.
     */
    fun sample(distance: Float, out: FloatArray): Int {
        val seg = segmentAt(distance)
        val segLen = cum[seg + 1] - cum[seg]
        val dx = xs[seg + 1] - xs[seg]
        val dy = ys[seg + 1] - ys[seg]
        val t = if (segLen > 0f) ((distance - cum[seg]) / segLen).coerceIn(0f, 1f) else 0f
        out[0] = xs[seg] + dx * t
        out[1] = ys[seg] + dy * t
        if (segLen > 0f) { out[2] = dx / segLen; out[3] = dy / segLen } else { out[2] = 1f; out[3] = 0f }
        return seg
    }

    /** Shortest distance from (px,py) to the polyline; used for range checks and validation. */
    fun distanceTo(px: Float, py: Float): Float {
        var best = Float.MAX_VALUE
        for (i in 0 until count - 1) {
            val ax = xs[i]; val ay = ys[i]
            val bx = xs[i + 1]; val by = ys[i + 1]
            val vx = bx - ax; val vy = by - ay
            val len2 = vx * vx + vy * vy
            val t = if (len2 > 0f) (((px - ax) * vx + (py - ay) * vy) / len2).coerceIn(0f, 1f) else 0f
            val cx = ax + vx * t - px
            val cy = ay + vy * t - py
            val d = sqrt(cx * cx + cy * cy)
            if (d < best) best = d
        }
        return best
    }

    companion object {
        fun of(p: PathDef) = PathGeometry(
            FloatArray(p.points.size) { p.points[it].centerX() },
            FloatArray(p.points.size) { p.points[it].centerY() },
        )
    }
}
