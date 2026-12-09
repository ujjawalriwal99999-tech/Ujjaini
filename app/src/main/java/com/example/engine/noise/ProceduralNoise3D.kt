package com.example.engine.noise

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin

/**
 * Deterministic 3D procedural noise suite (Value/Gradient FBM, Ridged Multifractal,
 * Domain Warping, and Crater/Island masks) evaluated directly on 3D unit sphere coordinates
 * so spherical worlds have zero UV seam artifacts.
 */
class ProceduralNoise3D(seed: Long) {

    private val perm = IntArray(512)

    init {
        val p = IntArray(256) { it }
        var state = seed xor 0x5DEECE66DL
        for (i in 255 downTo 1) {
            state = state * 6364136223846793005L + 1442695040888963407L
            val j = ((state ushr 33) % (i + 1)).toInt().let { if (it < 0) it + i + 1 else it }
            val tmp = p[i]
            p[i] = p[j]
            p[j] = tmp
        }
        for (i in 0 until 512) {
            perm[i] = p[i and 255]
        }
    }

    private fun fade(t: Float): Float = t * t * t * (t * (t * 6f - 15f) + 10f)

    private fun lerp(a: Float, b: Float, t: Float): Float = a + t * (b - a)

    private fun grad(hash: Int, x: Float, y: Float, z: Float): Float {
        val h = hash and 15
        val u = if (h < 8) x else y
        val v = if (h < 4) y else if (h == 12 || h == 14) x else z
        return (if ((h and 1) == 0) u else -u) + (if ((h and 2) == 0) v else -v)
    }

    fun noise3(x: Float, y: Float, z: Float): Float {
        val xi = floor(x).toInt()
        val yi = floor(y).toInt()
        val zi = floor(z).toInt()

        val xf = x - xi
        val yf = y - yi
        val zf = z - zi

        val u = fade(xf)
        val v = fade(yf)
        val w = fade(zf)

        val X = xi and 255
        val Y = yi and 255
        val Z = zi and 255

        val a = perm[X] + Y
        val aa = perm[a] + Z
        val ab = perm[a + 1] + Z
        val b = perm[X + 1] + Y
        val ba = perm[b] + Z
        val bb = perm[b + 1] + Z

        val res = lerp(
            lerp(
                lerp(grad(perm[aa], xf, yf, zf), grad(perm[ba], xf - 1f, yf, zf), u),
                lerp(grad(perm[ab], xf, yf - 1f, zf), grad(perm[bb], xf - 1f, yf - 1f, zf), u),
                v
            ),
            lerp(
                lerp(grad(perm[aa + 1], xf, yf, zf - 1f), grad(perm[ba + 1], xf - 1f, yf, zf - 1f), u),
                lerp(grad(perm[ab + 1], xf, yf - 1f, zf - 1f), grad(perm[bb + 1], xf - 1f, yf - 1f, zf - 1f), u),
                v
            ),
            w
        )
        return res.coerceIn(-1f, 1f)
    }

    fun fbm(x: Float, y: Float, z: Float, octaves: Int = 5, lacunarity: Float = 2.05f, gain: Float = 0.5f): Float {
        var sum = 0f
        var amp = 0.5f
        var freq = 1f
        var maxAmp = 0f
        for (i in 0 until octaves) {
            sum += noise3(x * freq, y * freq, z * freq) * amp
            maxAmp += amp
            freq *= lacunarity
            amp *= gain
        }
        return if (maxAmp > 0f) sum / maxAmp else 0f
    }

    fun ridged(x: Float, y: Float, z: Float, octaves: Int = 4): Float {
        var sum = 0f
        var amp = 0.5f
        var freq = 1f
        var weight = 1f
        var maxAmp = 0f
        for (i in 0 until octaves) {
            var n = 1f - abs(noise3(x * freq, y * freq, z * freq))
            n *= n * weight
            weight = (n * 1.8f).coerceIn(0f, 1f)
            sum += n * amp
            maxAmp += amp
            freq *= 2.1f
            amp *= 0.5f
        }
        return if (maxAmp > 0f) (sum / maxAmp) * 2f - 1f else 0f
    }

    fun warpedFbm(x: Float, y: Float, z: Float, warpStrength: Float = 0.45f, octaves: Int = 4): Float {
        val wx = fbm(x + 1.7f, y + 9.2f, z + 3.4f, 2) * warpStrength
        val wy = fbm(x + 8.3f, y + 2.8f, z + 5.1f, 2) * warpStrength
        val wz = fbm(x + 4.9f, y + 6.1f, z + 7.6f, 2) * warpStrength
        return fbm(x + wx, y + wy, z + wz, octaves)
    }

    fun craterField(x: Float, y: Float, z: Float): Float {
        val n = abs(noise3(x * 2.4f, y * 2.4f, z * 2.4f))
        val rim = sin((n * 3.14159f).coerceIn(0f, 3.14159f))
        return if (n < 0.26f) -0.55f + (n / 0.26f) * 0.85f else (rim - 0.5f) * 0.22f
    }
}
