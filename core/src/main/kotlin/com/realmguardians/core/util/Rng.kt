package com.realmguardians.core.util

/**
 * Deterministic, platform-independent RNG (xorshift32). Same seed gives the same map,
 * the same wave jitter and the same simulation on every device, which keeps
 * replays, bot playtests and unit tests reproducible.
 */
class Rng(seed: Int) {
    private var state: Int = if (seed == 0) 0x6D2B79F5 else seed

    fun nextInt(): Int {
        var x = state
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        state = x
        return x
    }

    /** Uniform in [0, bound). */
    fun nextInt(bound: Int): Int {
        require(bound > 0)
        return ((nextInt().toLong() and 0xFFFFFFFFL) % bound).toInt()
    }

    /** Uniform in [0, 1). */
    fun nextFloat(): Float = ((nextInt() ushr 8) and 0xFFFFFF) / 16777216f

    fun range(min: Float, max: Float): Float = min + (max - min) * nextFloat()

    companion object {
        /** Stateless hash of a cell; used for value noise so it doesn't depend on iteration order. */
        fun hash2(x: Int, y: Int, seed: Int): Float {
            var h = seed * 374761393 + x * 668265263 + y * 1103515245
            h = (h xor (h ushr 13)) * 1274126177
            h = h xor (h ushr 16)
            return ((h ushr 8) and 0xFFFFFF) / 16777216f
        }

        /** Smooth value noise in [0,1]; `scale` is the feature size in cells. */
        fun valueNoise(x: Float, y: Float, scale: Float, seed: Int): Float {
            val fx = x / scale
            val fy = y / scale
            val x0 = kotlin.math.floor(fx).toInt()
            val y0 = kotlin.math.floor(fy).toInt()
            val tx = smooth(fx - x0)
            val ty = smooth(fy - y0)
            val a = hash2(x0, y0, seed)
            val b = hash2(x0 + 1, y0, seed)
            val c = hash2(x0, y0 + 1, seed)
            val d = hash2(x0 + 1, y0 + 1, seed)
            val top = a + (b - a) * tx
            val bottom = c + (d - c) * tx
            return top + (bottom - top) * ty
        }

        private fun smooth(t: Float) = t * t * (3f - 2f * t)
    }
}
