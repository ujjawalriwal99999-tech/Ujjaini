package com.example.engine.mesh

import com.example.domain.model.BrushFalloff
import com.example.domain.model.MaterialProperties
import com.example.domain.model.MaterialSlot
import com.example.domain.model.PlanetGenerationConfig
import com.example.domain.model.PlanetShape
import com.example.domain.model.PlanetStyle
import com.example.domain.model.SurfaceType
import com.example.domain.model.TerrainBrushSettings
import com.example.domain.model.TerrainBrushType
import com.example.domain.model.WaterConfig
import com.example.engine.noise.ProceduralNoise3D
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class PlanetMeshBuffers(
    val vertexData: FloatArray, // 11 floats per vertex: px,py,pz, nx,ny,nz, r,g,b, emissive, waterDepth
    val indices: IntArray,
    val vertexCount: Int,
    val triangleCount: Int
) {
    companion object {
        const val FLOATS_PER_VERTEX = 11
    }
}

data class RaycastHit(
    val nx: Float,
    val ny: Float,
    val nz: Float,
    val radius: Float,
    val distance: Float
)

/**
 * Procedural Cube-Sphere Terrain Engine.
 * Uses 6 faces of resolution N x N mapped onto a unit sphere via normalized cube coordinates.
 * Guarantees seamless topology across cube edges using a precomputed seam equivalence table.
 */
object CubeSphereTerrain {

    private val faceNormals = arrayOf(
        floatArrayOf(1f, 0f, 0f),   // +X
        floatArrayOf(-1f, 0f, 0f),  // -X
        floatArrayOf(0f, 1f, 0f),   // +Y
        floatArrayOf(0f, -1f, 0f),  // -Y
        floatArrayOf(0f, 0f, 1f),   // +Z
        floatArrayOf(0f, 0f, -1f)   // -Z
    )

    private val faceAxisU = arrayOf(
        floatArrayOf(0f, 0f, -1f),
        floatArrayOf(0f, 0f, 1f),
        floatArrayOf(1f, 0f, 0f),
        floatArrayOf(1f, 0f, 0f),
        floatArrayOf(1f, 0f, 0f),
        floatArrayOf(-1f, 0f, 0f)
    )

    private val faceAxisV = arrayOf(
        floatArrayOf(0f, -1f, 0f),
        floatArrayOf(0f, -1f, 0f),
        floatArrayOf(0f, 0f, 1f),
        floatArrayOf(0f, 0f, -1f),
        floatArrayOf(0f, -1f, 0f),
        floatArrayOf(0f, -1f, 0f)
    )

    fun vertexCountForResolution(res: Int): Int = 6 * (res + 1) * (res + 1)

    fun unitNormalAt(face: Int, iu: Int, iv: Int, res: Int, shape: PlanetShape = PlanetShape.SPHERE): FloatArray {
        val u = (iu.toFloat() / res.toFloat()) * 2f - 1f
        val v = (iv.toFloat() / res.toFloat()) * 2f - 1f
        val n = faceNormals[face]
        val au = faceAxisU[face]
        val av = faceAxisV[face]
        // Spherified cube projection for uniform triangle area
        var x = n[0] + u * au[0] + v * av[0]
        var y = n[1] + u * au[1] + v * av[1]
        var z = n[2] + u * au[2] + v * av[2]
        val x2 = x * x
        val y2 = y * y
        val z2 = z * z
        val sx = x * sqrt(max(0f, 1f - y2 * 0.5f - z2 * 0.5f + y2 * z2 / 3f))
        val sy = y * sqrt(max(0f, 1f - z2 * 0.5f - x2 * 0.5f + z2 * x2 / 3f))
        val sz = z * sqrt(max(0f, 1f - x2 * 0.5f - y2 * 0.5f + x2 * y2 / 3f))
        val len = sqrt(sx * sx + sy * sy + sz * sz).coerceAtLeast(1e-6f)
        var nx = sx / len
        var ny = sy / len
        var nz = sz / len
        if (shape == PlanetShape.OBLATE) {
            ny *= 0.88f
            val l2 = sqrt(nx * nx + ny * ny + nz * nz)
            nx /= l2; ny /= l2; nz /= l2
        }
        return floatArrayOf(nx, ny, nz)
    }

    fun generateUnitSphereDirections(res: Int, shape: PlanetShape): FloatArray {
        val total = vertexCountForResolution(res)
        val dirs = FloatArray(total * 3)
        val stride = res + 1
        var idx = 0
        for (f in 0 until 6) {
            for (iv in 0..res) {
                for (iu in 0..res) {
                    val dir = unitNormalAt(f, iu, iv, res, shape)
                    dirs[idx++] = dir[0]
                    dirs[idx++] = dir[1]
                    dirs[idx++] = dir[2]
                }
            }
        }
        return dirs
    }

    /**
     * Generates deterministic heightmap values in [-0.45, +0.55] relative to base radius 1.0f.
     */
    fun generateHeightData(res: Int, config: PlanetGenerationConfig): FloatArray {
        val total = vertexCountForResolution(res)
        val heights = FloatArray(total)
        val noise = ProceduralNoise3D(config.seed)
        val dirs = generateUnitSphereDirections(res, config.shape)

        val freq = 1.2f + config.terrainDensity * 3.2f
        val oceanBias = (config.landOceanRatio - 0.5f) * 0.38f

        for (i in 0 until total) {
            val nx = dirs[i * 3]
            val ny = dirs[i * 3 + 1]
            val nz = dirs[i * 3 + 2]

            val sx = nx * freq
            val sy = ny * freq
            val sz = nz * freq

            val base = when (config.surfaceType) {
                SurfaceType.CONTINENTAL -> noise.warpedFbm(sx, sy, sz, 0.42f, 5)
                SurfaceType.ARCHIPELAGO -> {
                    val n = noise.fbm(sx * 1.45f, sy * 1.45f, sz * 1.45f, 5)
                    n - 0.10f + sin(n * 4.2f) * 0.15f
                }
                SurfaceType.CANYONS -> {
                    val f = noise.warpedFbm(sx * 1.15f, sy * 1.15f, sz * 1.15f, 0.35f, 4)
                    val terrace = floor((f + 1f) * 4.5f) / 4.5f - 1f
                    f * 0.45f + terrace * 0.55f
                }
                SurfaceType.CRATERED -> {
                    noise.fbm(sx, sy, sz, 4) * 0.48f + noise.craterField(sx, sy, sz) * 0.52f
                }
                SurfaceType.HIGHLANDS -> {
                    noise.fbm(sx * 1.25f, sy * 1.25f, sz * 1.25f, 5) * 0.6f + 0.12f
                }
            }

            val ridge = noise.ridged(sx * 1.65f + 12.1f, sy * 1.65f - 4.3f, sz * 1.65f + 7.9f, 4)
            val mountainMask = ((noise.fbm(sx * 0.7f - 5.1f, sy * 0.7f, sz * 0.7f + 2.3f, 2) + 0.35f) *
                config.mountainDistribution * 1.6f).coerceIn(0f, 1.3f)

            val islands = if (config.islandGeneration > 0.05f) {
                val isl = noise.fbm(sx * 2.9f + 23f, sy * 2.9f - 11f, sz * 2.9f + 9f, 3)
                max(0f, isl - 0.16f) * config.islandGeneration * 0.85f
            } else 0f

            var h = (base * 0.72f + max(0f, ridge) * mountainMask * 0.48f + islands) * config.terrainHeight + oceanBias

            // Apply planet shape modifiers
            when (config.shape) {
                PlanetShape.ASTEROID -> {
                    val lump = noise.fbm(nx * 1.3f, ny * 1.3f, nz * 1.3f, 2)
                    h += lump * 0.20f
                }
                PlanetShape.FLOATING_PLATEAUS -> {
                    val step = floor((h + 0.5f) * 7f) / 7f - 0.5f
                    h = h * 0.35f + step * 0.65f
                }
                else -> {}
            }

            // Style nudges
            when (config.style) {
                PlanetStyle.OCEAN -> h -= 0.06f
                PlanetStyle.VOLCANIC -> {
                    if (ridge > 0.48f) h += (ridge - 0.48f) * 0.25f
                }
                PlanetStyle.ICE -> {
                    val polar = abs(ny)
                    h += polar * 0.04f
                }
                else -> {}
            }

            heights[i] = h.coerceIn(-0.42f, 0.62f)
        }

        return heights
    }

    /**
     * Finds equivalent vertices along cube edges so smoothing & erosion remain 100% watertight.
     */
    fun buildSeamGroups(res: Int, dirs: FloatArray): List<IntArray> {
        val total = vertexCountForResolution(res)
        val buckets = HashMap<Long, MutableList<Int>>(total / 4)
        val stride = res + 1
        for (f in 0 until 6) {
            for (iv in 0..res) {
                for (iu in 0..res) {
                    if (iu == 0 || iu == res || iv == 0 || iv == res) {
                        val idx = (f * stride + iv) * stride + iu
                        val kx = (dirs[idx * 3] * 10000f).roundToInt().toLong() + 20000L
                        val ky = (dirs[idx * 3 + 1] * 10000f).roundToInt().toLong() + 20000L
                        val kz = (dirs[idx * 3 + 2] * 10000f).roundToInt().toLong() + 20000L
                        val key = (kx shl 32) or (ky shl 16) or kz
                        buckets.getOrPut(key) { mutableListOf() }.add(idx)
                    }
                }
            }
        }
        return buckets.values.filter { it.size > 1 }.map { it.toIntArray() }
    }

    fun stitchSeams(heights: FloatArray, seamGroups: List<IntArray>) {
        for (group in seamGroups) {
            var sum = 0f
            for (idx in group) sum += heights[idx]
            val avg = sum / group.size
            for (idx in group) heights[idx] = avg
        }
    }

    /**
     * Applies a real-time sculpting brush directly onto the spherical heightmap.
     * Returns true if any vertices were modified.
     */
    fun applyBrush(
        res: Int,
        dirs: FloatArray,
        heights: FloatArray,
        seamGroups: List<IntArray>,
        hitNx: Float,
        hitNy: Float,
        hitNz: Float,
        brush: TerrainBrushSettings,
        strokeSeed: Long
    ): Boolean {
        val total = heights.size
        val radiusRad = brush.size.coerceIn(0.04f, 0.65f)
        val cosThreshold = cos(radiusRad)
        val strength = brush.strength.coerceIn(0.02f, 1.0f)

        // Precompute average height inside brush for FLATTEN / SMOOTH / ISLAND
        var avgHeight = 0f
        var hitCount = 0
        var centerHeight = 0f
        var bestDot = -2f

        for (i in 0 until total) {
            val dot = dirs[i * 3] * hitNx + dirs[i * 3 + 1] * hitNy + dirs[i * 3 + 2] * hitNz
            if (dot > bestDot) {
                bestDot = dot
                centerHeight = heights[i]
            }
            if (dot >= cosThreshold) {
                avgHeight += heights[i]
                hitCount++
            }
        }
        if (hitCount == 0) return false
        avgHeight /= hitCount.toFloat()

        val noise = if (brush.brushType == TerrainBrushType.MOUNTAIN || brush.brushType == TerrainBrushType.ISLAND) {
            ProceduralNoise3D(strokeSeed)
        } else null

        val stride = res + 1
        val snapshot = if (brush.brushType == TerrainBrushType.SMOOTH || brush.brushType == TerrainBrushType.EROSION) {
            heights.copyOf()
        } else null

        for (i in 0 until total) {
            val vx = dirs[i * 3]
            val vy = dirs[i * 3 + 1]
            val vz = dirs[i * 3 + 2]
            val dot = (vx * hitNx + vy * hitNy + vz * hitNz).coerceIn(-1f, 1f)
            if (dot < cosThreshold) continue

            val angle = acos(dot)
            val t = (1f - angle / radiusRad).coerceIn(0f, 1f)
            val weight = when (brush.falloff) {
                BrushFalloff.SMOOTH -> t * t * (3f - 2f * t)
                BrushFalloff.LINEAR -> t
                BrushFalloff.SHARP -> t * t * t
            } * strength

            when (brush.brushType) {
                TerrainBrushType.RAISE -> heights[i] += weight * 0.045f
                TerrainBrushType.LOWER -> heights[i] -= weight * 0.045f
                TerrainBrushType.FLATTEN -> {
                    heights[i] += (centerHeight - heights[i]) * weight * 0.55f
                }
                TerrainBrushType.SMOOTH -> {
                    val src = snapshot!!
                    val nAvg = localNeighborAverage(i, res, stride, src)
                    heights[i] += (nAvg - src[i]) * weight * 0.65f
                }
                TerrainBrushType.MOUNTAIN -> {
                    val r = noise!!.ridged(vx * 9f, vy * 9f, vz * 9f, 3)
                    val peak = (0.65f + max(0f, r) * 0.9f)
                    heights[i] += weight * peak * 0.055f
                }
                TerrainBrushType.VALLEY -> {
                    val carve = weight * weight
                    heights[i] -= carve * 0.06f
                }
                TerrainBrushType.ISLAND -> {
                    val shelf = if (t > 0.35f) 0.16f + (t - 0.35f) * 0.25f else t * 0.4f
                    val n = noise!!.fbm(vx * 11f, vy * 11f, vz * 11f, 3) * 0.04f
                    val target = max(heights[i], shelf + n)
                    heights[i] += (target - heights[i]) * weight * 0.55f
                }
                TerrainBrushType.EROSION -> {
                    val src = snapshot!!
                    val nAvg = localNeighborAverage(i, res, stride, src)
                    val diff = src[i] - nAvg
                    // Thermal talus erosion: steep spikes slump downward
                    if (abs(diff) > 0.008f) {
                        heights[i] -= diff * weight * 0.5f
                    }
                }
                TerrainBrushType.RIVER_CARVE -> {
                    val target = min(heights[i], -0.055f)
                    heights[i] += (target - heights[i]) * weight * 0.75f
                }
            }
            heights[i] = heights[i].coerceIn(-0.42f, 0.65f)
        }

        if (brush.brushType == TerrainBrushType.SMOOTH || brush.brushType == TerrainBrushType.EROSION) {
            stitchSeams(heights, seamGroups)
        }
        return true
    }

    private fun localNeighborAverage(idx: Int, res: Int, stride: Int, heights: FloatArray): Float {
        val faceSize = stride * stride
        val face = idx / faceSize
        val rem = idx % faceSize
        val iv = rem / stride
        val iu = rem % stride
        var sum = heights[idx]
        var count = 1
        val offsets = arrayOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)
        for ((du, dv) in offsets) {
            val nu = iu + du
            val nv = iv + dv
            if (nu in 0..res && nv in 0..res) {
                sum += heights[(face * stride + nv) * stride + nu]
                count++
            }
        }
        return sum / count.toFloat()
    }

    /**
     * Builds interleaved OpenGL vertex + index buffers from heightData, waterConfig, and materials.
     */
    fun buildMesh(
        res: Int,
        dirs: FloatArray,
        heights: FloatArray,
        seamGroups: List<IntArray>,
        config: PlanetGenerationConfig,
        waterConfig: WaterConfig,
        materials: Map<MaterialSlot, MaterialProperties>
    ): PlanetMeshBuffers {
        val totalVerts = vertexCountForResolution(res)
        val stride = res + 1
        val positions = FloatArray(totalVerts * 3)
        val normals = FloatArray(totalVerts * 3)

        val baseRadius = 1.0f
        for (i in 0 until totalVerts) {
            val r = baseRadius + heights[i]
            positions[i * 3] = dirs[i * 3] * r
            positions[i * 3 + 1] = dirs[i * 3 + 1] * r
            positions[i * 3 + 2] = dirs[i * 3 + 2] * r
        }

        // Build triangle indices
        val quadCount = 6 * res * res
        val indices = IntArray(quadCount * 6)
        var ii = 0
        for (f in 0 until 6) {
            val faceOffset = f * stride * stride
            for (iv in 0 until res) {
                for (iu in 0 until res) {
                    val i0 = faceOffset + iv * stride + iu
                    val i1 = i0 + 1
                    val i2 = i0 + stride
                    val i3 = i2 + 1
                    // Counter-clockwise outward winding
                    indices[ii++] = i0
                    indices[ii++] = i2
                    indices[ii++] = i1
                    indices[ii++] = i1
                    indices[ii++] = i2
                    indices[ii++] = i3
                }
            }
        }

        // Accumulate smooth triangle normals
        var t = 0
        while (t < indices.size) {
            val a = indices[t]
            val b = indices[t + 1]
            val c = indices[t + 2]
            val ax = positions[a * 3]; val ay = positions[a * 3 + 1]; val az = positions[a * 3 + 2]
            val bx = positions[b * 3]; val by = positions[b * 3 + 1]; val bz = positions[b * 3 + 2]
            val cx = positions[c * 3]; val cy = positions[c * 3 + 1]; val cz = positions[c * 3 + 2]
            val abx = bx - ax; val aby = by - ay; val abz = bz - az
            val acx = cx - ax; val acy = cy - ay; val acz = cz - az
            val fnx = aby * acz - abz * acy
            val fny = abz * acx - abx * acz
            val fnz = abx * acy - aby * acx
            normals[a * 3] += fnx; normals[a * 3 + 1] += fny; normals[a * 3 + 2] += fnz
            normals[b * 3] += fnx; normals[b * 3 + 1] += fny; normals[b * 3 + 2] += fnz
            normals[c * 3] += fnx; normals[c * 3 + 1] += fny; normals[c * 3 + 2] += fnz
            t += 3
        }

        // Average normals across cube seams so seams are invisible
        for (group in seamGroups) {
            var sx = 0f; var sy = 0f; var sz = 0f
            for (idx in group) {
                sx += normals[idx * 3]
                sy += normals[idx * 3 + 1]
                sz += normals[idx * 3 + 2]
            }
            for (idx in group) {
                normals[idx * 3] = sx
                normals[idx * 3 + 1] = sy
                normals[idx * 3 + 2] = sz
            }
        }

        for (i in 0 until totalVerts) {
            val nx = normals[i * 3]
            val ny = normals[i * 3 + 1]
            val nz = normals[i * 3 + 2]
            val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-6f)
            normals[i * 3] = nx / len
            normals[i * 3 + 1] = ny / len
            normals[i * 3 + 2] = nz / len
        }

        // Parse material RGB colors
        val grassRgb = parseHexRgb(materials[MaterialSlot.GRASS]?.colorHex ?: "#3B9E4B")
        val sandRgb = parseHexRgb(materials[MaterialSlot.SAND]?.colorHex ?: "#E3C888")
        val rockRgb = parseHexRgb(materials[MaterialSlot.ROCK]?.colorHex ?: "#6D7682")
        val snowRgb = parseHexRgb(materials[MaterialSlot.SNOW]?.colorHex ?: "#F1F5F9")
        val iceRgb = parseHexRgb(materials[MaterialSlot.ICE]?.colorHex ?: "#A5F3FC")
        val lavaRgb = parseHexRgb(materials[MaterialSlot.LAVA]?.colorHex ?: "#F97316")
        val soilRgb = parseHexRgb(materials[MaterialSlot.SOIL]?.colorHex ?: "#7C583B")

        val vertexData = FloatArray(totalVerts * PlanetMeshBuffers.FLOATS_PER_VERTEX)
        val waterLevel = if (waterConfig.enabled) waterConfig.waterLevel else -1.0f

        for (i in 0 until totalVerts) {
            val h = heights[i]
            val dirY = abs(dirs[i * 3 + 1])
            val slope = 1f - max(0f,
                normals[i * 3] * dirs[i * 3] +
                    normals[i * 3 + 1] * dirs[i * 3 + 1] +
                    normals[i * 3 + 2] * dirs[i * 3 + 2]
            )
            val waterDepth = waterLevel - h

            var r: Float
            var g: Float
            var b: Float
            var emissive = 0f

            when (config.style) {
                PlanetStyle.VOLCANIC -> {
                    when {
                        waterDepth > 0f && waterConfig.enabled -> {
                            r = lavaRgb[0]; g = lavaRgb[1]; b = lavaRgb[2]
                            emissive = 0.85f
                        }
                        h < waterLevel + 0.03f -> {
                            r = soilRgb[0]; g = soilRgb[1]; b = soilRgb[2]
                        }
                        h > 0.17f -> {
                            r = lavaRgb[0] * 0.9f + rockRgb[0] * 0.1f
                            g = lavaRgb[1] * 0.7f + rockRgb[1] * 0.3f
                            b = lavaRgb[2] * 0.6f + rockRgb[2] * 0.4f
                            emissive = 0.45f
                        }
                        else -> {
                            r = rockRgb[0]; g = rockRgb[1]; b = rockRgb[2]
                        }
                    }
                }
                PlanetStyle.ICE -> {
                    when {
                        h < waterLevel + 0.02f -> {
                            r = iceRgb[0]; g = iceRgb[1]; b = iceRgb[2]
                        }
                        slope > 0.16f -> {
                            r = rockRgb[0]; g = rockRgb[1]; b = rockRgb[2]
                        }
                        else -> {
                            r = snowRgb[0]; g = snowRgb[1]; b = snowRgb[2]
                        }
                    }
                }
                else -> {
                    // Earth / Desert / Ocean / Fantasy latitude + elevation + slope biome blending
                    val polarFactor = ((dirY - 0.74f) / 0.22f).coerceIn(0f, 1f)
                    val elevSnow = ((h - 0.16f) / 0.08f).coerceIn(0f, 1f)
                    val snowBlend = max(polarFactor * 0.85f, elevSnow)

                    val baseColor = when {
                        h < waterLevel + 0.022f -> sandRgb
                        h < waterLevel + 0.042f -> blendRgb(sandRgb, grassRgb, (h - (waterLevel + 0.022f)) / 0.02f)
                        slope > 0.14f -> rockRgb
                        h > 0.12f -> blendRgb(grassRgb, rockRgb, ((h - 0.12f) / 0.06f).coerceIn(0f, 1f))
                        else -> blendRgb(grassRgb, soilRgb, (slope / 0.14f).coerceIn(0f, 0.55f))
                    }

                    val finalRgb = if (snowBlend > 0.01f) {
                        val snowTarget = if (polarFactor > 0.7f) iceRgb else snowRgb
                        blendRgb(baseColor, snowTarget, snowBlend)
                    } else baseColor

                    r = finalRgb[0]; g = finalRgb[1]; b = finalRgb[2]
                    if (config.style == PlanetStyle.FANTASY && h > 0.20f) {
                        emissive = 0.22f
                    }
                }
            }

            val baseOut = i * PlanetMeshBuffers.FLOATS_PER_VERTEX
            vertexData[baseOut] = positions[i * 3]
            vertexData[baseOut + 1] = positions[i * 3 + 1]
            vertexData[baseOut + 2] = positions[i * 3 + 2]
            vertexData[baseOut + 3] = normals[i * 3]
            vertexData[baseOut + 4] = normals[i * 3 + 1]
            vertexData[baseOut + 5] = normals[i * 3 + 2]
            vertexData[baseOut + 6] = r
            vertexData[baseOut + 7] = g
            vertexData[baseOut + 8] = b
            vertexData[baseOut + 9] = emissive
            vertexData[baseOut + 10] = waterDepth
        }

        return PlanetMeshBuffers(
            vertexData = vertexData,
            indices = indices,
            vertexCount = totalVerts,
            triangleCount = indices.size / 3
        )
    }

    /**
     * Samples interpolated terrain height along any unit direction vector (nx, ny, nz).
     */
    fun sampleHeightAtDirection(
        res: Int,
        heights: FloatArray,
        nx: Float,
        ny: Float,
        nz: Float
    ): Float {
        val ax = abs(nx); val ay = abs(ny); val az = abs(nz)
        val face: Int
        val u: Float
        val v: Float
        if (ax >= ay && ax >= az) {
            if (nx > 0f) {
                face = 0; u = -nz / ax; v = -ny / ax
            } else {
                face = 1; u = nz / ax; v = -ny / ax
            }
        } else if (ay >= ax && ay >= az) {
            if (ny > 0f) {
                face = 2; u = nx / ay; v = nz / ay
            } else {
                face = 3; u = nx / ay; v = -nz / ay
            }
        } else {
            if (nz > 0f) {
                face = 4; u = nx / az; v = -ny / az
            } else {
                face = 5; u = -nx / az; v = -ny / az
            }
        }

        // Convert cube-face coords [-1, 1] back toward spherified grid coords roughly
        val fu = ((u * 0.5f + 0.5f) * res).coerceIn(0f, res.toFloat())
        val fv = ((v * 0.5f + 0.5f) * res).coerceIn(0f, res.toFloat())
        val u0 = floor(fu).toInt().coerceIn(0, res - 1)
        val v0 = floor(fv).toInt().coerceIn(0, res - 1)
        val tx = fu - u0
        val ty = fv - v0

        val stride = res + 1
        val faceOffset = face * stride * stride
        val h00 = heights[faceOffset + v0 * stride + u0]
        val h10 = heights[faceOffset + v0 * stride + u0 + 1]
        val h01 = heights[faceOffset + (v0 + 1) * stride + u0]
        val h11 = heights[faceOffset + (v0 + 1) * stride + u0 + 1]
        val hx0 = h00 + (h10 - h00) * tx
        val hx1 = h01 + (h11 - h01) * tx
        return hx0 + (hx1 - hx0) * ty
    }

    /**
     * Raycasts a 3D world-space ray against the displaced planet sphere (radius ~ 0.6..1.65).
     */
    fun raycastPlanet(
        rayOrigin: FloatArray,
        rayDir: FloatArray,
        planetScale: Float,
        res: Int,
        heights: FloatArray,
        waterLevel: Float?
    ): RaycastHit? {
        val maxR = 1.65f * planetScale
        val b = rayOrigin[0] * rayDir[0] + rayOrigin[1] * rayDir[1] + rayOrigin[2] * rayDir[2]
        val c = rayOrigin[0] * rayOrigin[0] + rayOrigin[1] * rayOrigin[1] + rayOrigin[2] * rayOrigin[2] - maxR * maxR
        val disc = b * b - c
        if (disc < 0f) return null

        val sqrtD = sqrt(disc)
        var tNear = max(0.05f, -b - sqrtD)
        val tFar = -b + sqrtD
        if (tFar <= tNear) return null

        val steps = 48
        val dt = (tFar - tNear) / steps
        var prevT = tNear
        var prevDiff = 1f

        for (s in 0..steps) {
            val t = tNear + s * dt
            val px = rayOrigin[0] + rayDir[0] * t
            val py = rayOrigin[1] + rayDir[1] * t
            val pz = rayOrigin[2] + rayDir[2] * t
            val distFromOrigin = sqrt(px * px + py * py + pz * pz).coerceAtLeast(1e-5f)
            val nx = px / distFromOrigin
            val ny = py / distFromOrigin
            val nz = pz / distFromOrigin
            val terrainH = sampleHeightAtDirection(res, heights, nx, ny, nz)
            val surfaceR = (1.0f + max(terrainH, waterLevel ?: -1f)) * planetScale
            val diff = distFromOrigin - surfaceR
            if (diff <= 0f) {
                // Refine intersection with binary search
                var lo = prevT
                var hi = t
                repeat(6) {
                    val mid = (lo + hi) * 0.5f
                    val mx = rayOrigin[0] + rayDir[0] * mid
                    val my = rayOrigin[1] + rayDir[1] * mid
                    val mz = rayOrigin[2] + rayDir[2] * mid
                    val mr = sqrt(mx * mx + my * my + mz * mz).coerceAtLeast(1e-5f)
                    val mh = sampleHeightAtDirection(res, heights, mx / mr, my / mr, mz / mr)
                    val ms = (1.0f + max(mh, waterLevel ?: -1f)) * planetScale
                    if (mr - ms <= 0f) hi = mid else lo = mid
                }
                val finalT = (lo + hi) * 0.5f
                val fx = rayOrigin[0] + rayDir[0] * finalT
                val fy = rayOrigin[1] + rayDir[1] * finalT
                val fz = rayOrigin[2] + rayDir[2] * finalT
                val fr = sqrt(fx * fx + fy * fy + fz * fz).coerceAtLeast(1e-5f)
                return RaycastHit(fx / fr, fy / fr, fz / fr, fr / planetScale, finalT)
            }
            prevT = t
            prevDiff = diff
        }
        return null
    }

    fun parseHexRgb(hex: String): FloatArray {
        val clean = hex.removePrefix("#")
        return try {
            val colorInt = clean.toLong(16).toInt()
            val r = ((colorInt shr 16) and 0xFF) / 255f
            val g = ((colorInt shr 8) and 0xFF) / 255f
            val b = (colorInt and 0xFF) / 255f
            floatArrayOf(r, g, b)
        } catch (_: Exception) {
            floatArrayOf(0.5f, 0.7f, 0.8f)
        }
    }

    private fun blendRgb(a: FloatArray, b: FloatArray, t: Float): FloatArray {
        val k = t.coerceIn(0f, 1f)
        return floatArrayOf(
            a[0] + (b[0] - a[0]) * k,
            a[1] + (b[1] - a[1]) * k,
            a[2] + (b[2] - a[2]) * k
        )
    }

    /**
     * Generates a smooth concentric water sphere or planetary ring mesh.
     */
    fun buildWaterSphereMesh(res: Int, waterRadius: Float): Pair<FloatArray, IntArray> {
        val dirs = generateUnitSphereDirections(res, PlanetShape.SPHERE)
        val total = vertexCountForResolution(res)
        val verts = FloatArray(total * 6) // px, py, pz, nx, ny, nz
        for (i in 0 until total) {
            val nx = dirs[i * 3]; val ny = dirs[i * 3 + 1]; val nz = dirs[i * 3 + 2]
            verts[i * 6] = nx * waterRadius
            verts[i * 6 + 1] = ny * waterRadius
            verts[i * 6 + 2] = nz * waterRadius
            verts[i * 6 + 3] = nx
            verts[i * 6 + 4] = ny
            verts[i * 6 + 5] = nz
        }
        val stride = res + 1
        val indices = IntArray(6 * res * res * 6)
        var ii = 0
        for (f in 0 until 6) {
            val faceOffset = f * stride * stride
            for (iv in 0 until res) {
                for (iu in 0 until res) {
                    val i0 = faceOffset + iv * stride + iu
                    val i1 = i0 + 1
                    val i2 = i0 + stride
                    val i3 = i2 + 1
                    indices[ii++] = i0; indices[ii++] = i2; indices[ii++] = i1
                    indices[ii++] = i1; indices[ii++] = i2; indices[ii++] = i3
                }
            }
        }
        return verts to indices
    }

    /**
     * Builds a planetary ring annulus mesh in the XZ plane tilted slightly.
     */
    fun buildPlanetaryRingMesh(innerRadius: Float = 1.48f, outerRadius: Float = 2.08f, segments: Int = 72): Pair<FloatArray, IntArray> {
        val verts = FloatArray((segments + 1) * 2 * 6)
        val indices = IntArray(segments * 6)
        var vi = 0
        for (s in 0..segments) {
            val angle = (s.toFloat() / segments) * (2f * PI.toFloat())
            val ca = cos(angle)
            val sa = sin(angle)
            // Inner
            verts[vi++] = ca * innerRadius; verts[vi++] = 0f; verts[vi++] = sa * innerRadius
            verts[vi++] = 0f; verts[vi++] = 1f; verts[vi++] = 0f
            // Outer
            verts[vi++] = ca * outerRadius; verts[vi++] = 0f; verts[vi++] = sa * outerRadius
            verts[vi++] = 0f; verts[vi++] = 1f; verts[vi++] = 0f
        }
        var ii = 0
        for (s in 0 until segments) {
            val a = s * 2
            val b = a + 1
            val c = a + 2
            val d = a + 3
            indices[ii++] = a; indices[ii++] = b; indices[ii++] = c
            indices[ii++] = c; indices[ii++] = b; indices[ii++] = d
        }
        return verts to indices
    }
}
