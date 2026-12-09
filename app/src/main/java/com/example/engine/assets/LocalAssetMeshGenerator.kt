package com.example.engine.assets

import com.example.domain.model.AssetType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class LocalAssetMesh(
    val assetType: AssetType,
    val vertexData: FloatArray, // 10 floats per vertex: px,py,pz, nx,ny,nz, r,g,b, emissive
    val vertexCount: Int
) {
    val triangleCount: Int get() = vertexCount / 3

    companion object {
        const val FLOATS_PER_VERTEX = 10
    }
}

/**
 * Generates self-contained local 3D meshes in local tangent space (+Y = surface up)
 * for all vegetation and building assets. Zero external file dependencies.
 */
object LocalAssetMeshGenerator {

    private val cache = HashMap<AssetType, LocalAssetMesh>()

    fun getMesh(type: AssetType): LocalAssetMesh {
        return cache.getOrPut(type) { buildAssetMesh(type) }
    }

    fun getAllAssets(): List<LocalAssetMesh> = AssetType.entries.map { getMesh(it) }

    private class MeshBuilder {
        private val floats = ArrayList<Float>(512)

        fun addTri(
            ax: Float, ay: Float, az: Float,
            bx: Float, by: Float, bz: Float,
            cx: Float, cy: Float, cz: Float,
            r: Float, g: Float, b: Float,
            emissive: Float = 0f
        ) {
            val abx = bx - ax; val aby = by - ay; val abz = bz - az
            val acx = cx - ax; val acy = cy - ay; val acz = cz - az
            var nx = aby * acz - abz * acy
            var ny = abz * acx - abx * acz
            var nz = abx * acy - aby * acx
            val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
            nx /= len; ny /= len; nz /= len
            pushVert(ax, ay, az, nx, ny, nz, r, g, b, emissive)
            pushVert(bx, by, bz, nx, ny, nz, r, g, b, emissive)
            pushVert(cx, cy, cz, nx, ny, nz, r, g, b, emissive)
        }

        private fun pushVert(
            x: Float, y: Float, z: Float,
            nx: Float, ny: Float, nz: Float,
            r: Float, g: Float, b: Float,
            emissive: Float
        ) {
            floats.add(x); floats.add(y); floats.add(z)
            floats.add(nx); floats.add(ny); floats.add(nz)
            floats.add(r); floats.add(g); floats.add(b)
            floats.add(emissive)
        }

        fun addBox(
            cx: Float, cy: Float, cz: Float,
            sx: Float, sy: Float, sz: Float,
            r: Float, g: Float, b: Float,
            emissive: Float = 0f
        ) {
            val hx = sx * 0.5f; val hy = sy * 0.5f; val hz = sz * 0.5f
            val x0 = cx - hx; val x1 = cx + hx
            val y0 = cy - hy; val y1 = cy + hy
            val z0 = cz - hz; val z1 = cz + hz
            // Front (+Z)
            addTri(x0, y0, z1, x1, y0, z1, x1, y1, z1, r, g, b, emissive)
            addTri(x0, y0, z1, x1, y1, z1, x0, y1, z1, r, g, b, emissive)
            // Back (-Z)
            addTri(x1, y0, z0, x0, y0, z0, x0, y1, z0, r, g, b, emissive)
            addTri(x1, y0, z0, x0, y1, z0, x1, y1, z0, r, g, b, emissive)
            // Right (+X)
            addTri(x1, y0, z1, x1, y0, z0, x1, y1, z0, r, g, b, emissive)
            addTri(x1, y0, z1, x1, y1, z0, x1, y1, z1, r, g, b, emissive)
            // Left (-X)
            addTri(x0, y0, z0, x0, y0, z1, x0, y1, z1, r, g, b, emissive)
            addTri(x0, y0, z0, x0, y1, z1, x0, y1, z0, r, g, b, emissive)
            // Top (+Y)
            addTri(x0, y1, z1, x1, y1, z1, x1, y1, z0, r, g, b, emissive)
            addTri(x0, y1, z1, x1, y1, z0, x0, y1, z0, r, g, b, emissive)
            // Bottom (-Y)
            addTri(x0, y0, z0, x1, y0, z0, x1, y0, z1, r, g, b, emissive)
            addTri(x0, y0, z0, x1, y0, z1, x0, y0, z1, r, g, b, emissive)
        }

        fun addCone(
            cx: Float, baseY: Float, cz: Float,
            radius: Float, height: Float, segments: Int,
            r: Float, g: Float, b: Float,
            emissive: Float = 0f
        ) {
            val tipY = baseY + height
            for (s in 0 until segments) {
                val a0 = (s.toFloat() / segments) * (2f * PI.toFloat())
                val a1 = ((s + 1).toFloat() / segments) * (2f * PI.toFloat())
                val x0 = cx + cos(a0) * radius; val z0 = cz + sin(a0) * radius
                val x1 = cx + cos(a1) * radius; val z1 = cz + sin(a1) * radius
                addTri(x0, baseY, z0, x1, baseY, z1, cx, tipY, cz, r, g, b, emissive)
                addTri(cx, baseY, cz, x1, baseY, z1, x0, baseY, z0, r * 0.7f, g * 0.7f, b * 0.7f, emissive)
            }
        }

        fun addCylinder(
            cx: Float, baseY: Float, cz: Float,
            radiusBottom: Float, radiusTop: Float, height: Float, segments: Int,
            r: Float, g: Float, b: Float,
            emissive: Float = 0f
        ) {
            val topY = baseY + height
            for (s in 0 until segments) {
                val a0 = (s.toFloat() / segments) * (2f * PI.toFloat())
                val a1 = ((s + 1).toFloat() / segments) * (2f * PI.toFloat())
                val bx0 = cx + cos(a0) * radiusBottom; val bz0 = cz + sin(a0) * radiusBottom
                val bx1 = cx + cos(a1) * radiusBottom; val bz1 = cz + sin(a1) * radiusBottom
                val tx0 = cx + cos(a0) * radiusTop; val tz0 = cz + sin(a0) * radiusTop
                val tx1 = cx + cos(a1) * radiusTop; val tz1 = cz + sin(a1) * radiusTop
                addTri(bx0, baseY, bz0, bx1, baseY, bz1, tx1, topY, tz1, r, g, b, emissive)
                addTri(bx0, baseY, bz0, tx1, topY, tz1, tx0, topY, tz0, r, g, b, emissive)
                addTri(cx, topY, cz, tx0, topY, tz0, tx1, topY, tz1, r, g, b, emissive)
            }
        }

        fun addRoofPyramid(
            cx: Float, baseY: Float, cz: Float,
            width: Float, depth: Float, height: Float,
            r: Float, g: Float, b: Float
        ) {
            val hx = width * 0.5f; val hz = depth * 0.5f
            val tipY = baseY + height
            addTri(cx - hx, baseY, cz + hz, cx + hx, baseY, cz + hz, cx, tipY, cz, r, g, b)
            addTri(cx + hx, baseY, cz + hz, cx + hx, baseY, cz - hz, cx, tipY, cz, r, g, b)
            addTri(cx + hx, baseY, cz - hz, cx - hx, baseY, cz - hz, cx, tipY, cz, r, g, b)
            addTri(cx - hx, baseY, cz - hz, cx - hx, baseY, cz + hz, cx, tipY, cz, r, g, b)
        }

        fun build(type: AssetType): LocalAssetMesh {
            val arr = floats.toFloatArray()
            return LocalAssetMesh(type, arr, arr.size / LocalAssetMesh.FLOATS_PER_VERTEX)
        }
    }

    private fun buildAssetMesh(type: AssetType): LocalAssetMesh {
        val m = MeshBuilder()
        when (type) {
            AssetType.PINE_TREE -> {
                m.addCylinder(0f, -0.005f, 0f, 0.011f, 0.008f, 0.032f, 6, 0.44f, 0.28f, 0.16f)
                m.addCone(0f, 0.022f, 0f, 0.034f, 0.055f, 7, 0.14f, 0.48f, 0.23f)
                m.addCone(0f, 0.048f, 0f, 0.027f, 0.048f, 7, 0.17f, 0.56f, 0.27f)
                m.addCone(0f, 0.072f, 0f, 0.018f, 0.038f, 7, 0.22f, 0.64f, 0.31f)
            }
            AssetType.SNOW_PINE -> {
                m.addCylinder(0f, -0.005f, 0f, 0.011f, 0.008f, 0.032f, 6, 0.38f, 0.25f, 0.18f)
                m.addCone(0f, 0.022f, 0f, 0.034f, 0.055f, 7, 0.16f, 0.40f, 0.32f)
                m.addCone(0f, 0.050f, 0f, 0.026f, 0.045f, 7, 0.78f, 0.88f, 0.94f)
                m.addCone(0f, 0.074f, 0f, 0.017f, 0.036f, 7, 0.95f, 0.98f, 1.0f)
            }
            AssetType.OAK_TREE -> {
                m.addCylinder(0f, -0.005f, 0f, 0.013f, 0.010f, 0.045f, 6, 0.48f, 0.30f, 0.17f)
                m.addBox(0f, 0.060f, 0f, 0.052f, 0.042f, 0.052f, 0.22f, 0.62f, 0.26f)
                m.addBox(0.018f, 0.074f, 0.010f, 0.034f, 0.030f, 0.034f, 0.28f, 0.70f, 0.30f)
                m.addBox(-0.016f, 0.068f, -0.012f, 0.032f, 0.028f, 0.032f, 0.18f, 0.55f, 0.22f)
            }
            AssetType.PALM_TREE -> {
                m.addCylinder(0f, -0.005f, 0f, 0.010f, 0.008f, 0.035f, 6, 0.56f, 0.40f, 0.24f)
                m.addCylinder(0.005f, 0.028f, 0f, 0.008f, 0.006f, 0.038f, 6, 0.60f, 0.44f, 0.26f)
                for (i in 0 until 5) {
                    val a = i * (2f * PI.toFloat() / 5f)
                    val dx = cos(a) * 0.024f
                    val dz = sin(a) * 0.024f
                    m.addBox(0.005f + dx, 0.066f, dz, 0.038f, 0.008f, 0.014f, 0.26f, 0.72f, 0.24f)
                }
            }
            AssetType.GRASS_TUFT -> {
                for (i in 0 until 5) {
                    val a = i * 1.25f
                    val ox = cos(a) * 0.012f
                    val oz = sin(a) * 0.012f
                    m.addCone(ox, -0.002f, oz, 0.008f, 0.026f + (i % 2) * 0.01f, 4, 0.30f, 0.74f, 0.28f)
                }
            }
            AssetType.FLOWER_PATCH -> {
                m.addBox(0f, 0.004f, 0f, 0.038f, 0.008f, 0.038f, 0.22f, 0.60f, 0.24f)
                m.addBox(-0.010f, 0.016f, 0.008f, 0.012f, 0.014f, 0.012f, 0.98f, 0.42f, 0.55f, 0.12f)
                m.addBox(0.011f, 0.015f, -0.009f, 0.012f, 0.013f, 0.012f, 0.98f, 0.82f, 0.25f, 0.12f)
                m.addBox(0.004f, 0.017f, 0.010f, 0.011f, 0.014f, 0.011f, 0.72f, 0.52f, 0.98f, 0.12f)
            }
            AssetType.BOULDER_ROCK -> {
                m.addBox(0f, 0.014f, 0f, 0.042f, 0.028f, 0.036f, 0.50f, 0.54f, 0.58f)
                m.addRoofPyramid(0f, 0.028f, 0f, 0.038f, 0.034f, 0.018f, 0.58f, 0.62f, 0.66f)
            }
            AssetType.BUSH -> {
                m.addBox(0f, 0.014f, 0f, 0.036f, 0.026f, 0.036f, 0.18f, 0.56f, 0.24f)
                m.addBox(0.012f, 0.012f, 0.010f, 0.024f, 0.020f, 0.024f, 0.24f, 0.66f, 0.28f)
            }
            AssetType.FOREST_CLUSTER -> {
                val offsets = arrayOf(
                    floatArrayOf(0f, 0f, 1.0f),
                    floatArrayOf(0.032f, 0.022f, 0.85f),
                    floatArrayOf(-0.030f, 0.018f, 0.9f),
                    floatArrayOf(0.010f, -0.034f, 0.8f)
                )
                for ((ox, oz, s) in offsets) {
                    m.addCylinder(ox, -0.004f, oz, 0.008f * s, 0.006f * s, 0.026f * s, 5, 0.44f, 0.28f, 0.16f)
                    m.addCone(ox, 0.018f * s, oz, 0.026f * s, 0.046f * s, 6, 0.16f, 0.52f, 0.25f)
                    m.addCone(ox, 0.042f * s, oz, 0.019f * s, 0.038f * s, 6, 0.22f, 0.62f, 0.30f)
                }
            }
            AssetType.CACTUS -> {
                m.addCylinder(0f, -0.005f, 0f, 0.012f, 0.011f, 0.068f, 6, 0.22f, 0.62f, 0.26f)
                m.addBox(0.016f, 0.036f, 0f, 0.022f, 0.010f, 0.010f, 0.20f, 0.58f, 0.24f)
                m.addCylinder(0.023f, 0.036f, 0f, 0.007f, 0.007f, 0.024f, 5, 0.24f, 0.66f, 0.28f)
                m.addBox(-0.015f, 0.026f, 0f, 0.020f, 0.010f, 0.010f, 0.20f, 0.58f, 0.24f)
                m.addCylinder(-0.022f, 0.026f, 0f, 0.007f, 0.007f, 0.020f, 5, 0.24f, 0.66f, 0.28f)
            }
            AssetType.HOUSE -> {
                m.addBox(0f, 0.018f, 0f, 0.048f, 0.038f, 0.044f, 0.88f, 0.84f, 0.78f)
                m.addRoofPyramid(0f, 0.037f, 0f, 0.056f, 0.052f, 0.028f, 0.76f, 0.28f, 0.22f)
                // Glowing window panes
                m.addBox(0f, 0.020f, 0.023f, 0.016f, 0.014f, 0.004f, 1.0f, 0.85f, 0.40f, 0.95f)
                m.addBox(0.025f, 0.020f, 0f, 0.004f, 0.014f, 0.016f, 1.0f, 0.85f, 0.40f, 0.95f)
            }
            AssetType.MODERN_BUILDING -> {
                m.addBox(0f, 0.045f, 0f, 0.046f, 0.095f, 0.046f, 0.26f, 0.34f, 0.45f)
                m.addBox(0f, 0.096f, 0f, 0.034f, 0.012f, 0.034f, 0.36f, 0.45f, 0.58f)
                // Glowing skyscraper window strips
                for (row in 0 until 4) {
                    val wy = 0.020f + row * 0.020f
                    m.addBox(0f, wy, 0.024f, 0.034f, 0.007f, 0.003f, 0.55f, 0.88f, 1.0f, 0.90f)
                    m.addBox(0f, wy, -0.024f, 0.034f, 0.007f, 0.003f, 0.55f, 0.88f, 1.0f, 0.90f)
                }
            }
            AssetType.ROAD_SEGMENT -> {
                m.addBox(0f, 0.003f, 0f, 0.040f, 0.006f, 0.088f, 0.22f, 0.24f, 0.28f)
                m.addBox(0f, 0.007f, 0f, 0.005f, 0.002f, 0.068f, 0.96f, 0.82f, 0.28f, 0.35f)
            }
            AssetType.BRIDGE_ARCH -> {
                m.addBox(-0.032f, 0.012f, 0f, 0.018f, 0.026f, 0.034f, 0.62f, 0.64f, 0.68f)
                m.addBox(0.032f, 0.012f, 0f, 0.018f, 0.026f, 0.034f, 0.62f, 0.64f, 0.68f)
                m.addBox(0f, 0.028f, 0f, 0.090f, 0.010f, 0.036f, 0.72f, 0.74f, 0.78f)
                m.addBox(0f, 0.036f, 0.015f, 0.088f, 0.008f, 0.004f, 0.95f, 0.65f, 0.25f, 0.55f)
                m.addBox(0f, 0.036f, -0.015f, 0.088f, 0.008f, 0.004f, 0.95f, 0.65f, 0.25f, 0.55f)
            }
            AssetType.TOWER -> {
                m.addCylinder(0f, -0.003f, 0f, 0.022f, 0.016f, 0.082f, 8, 0.66f, 0.68f, 0.72f)
                m.addCone(0f, 0.079f, 0f, 0.024f, 0.034f, 8, 0.24f, 0.52f, 0.86f)
                m.addBox(0f, 0.072f, 0f, 0.034f, 0.008f, 0.034f, 1.0f, 0.84f, 0.35f, 0.95f)
            }
            AssetType.CITY_BLOCK -> {
                m.addBox(-0.022f, 0.034f, -0.015f, 0.030f, 0.072f, 0.030f, 0.30f, 0.38f, 0.50f)
                m.addBox(0.022f, 0.024f, 0.018f, 0.032f, 0.052f, 0.032f, 0.42f, 0.48f, 0.58f)
                m.addBox(-0.018f, 0.018f, 0.022f, 0.028f, 0.040f, 0.028f, 0.54f, 0.50f, 0.48f)
                m.addBox(0.020f, 0.044f, -0.020f, 0.026f, 0.090f, 0.026f, 0.24f, 0.32f, 0.44f)
                m.addBox(-0.022f, 0.052f, -0.015f, 0.032f, 0.008f, 0.032f, 0.45f, 0.88f, 1.0f, 0.95f)
                m.addBox(0.020f, 0.072f, -0.020f, 0.028f, 0.010f, 0.028f, 1.0f, 0.82f, 0.35f, 0.95f)
            }
            AssetType.VILLAGE_HUT -> {
                m.addCylinder(0f, -0.003f, 0f, 0.024f, 0.022f, 0.028f, 8, 0.78f, 0.68f, 0.52f)
                m.addCone(0f, 0.025f, 0f, 0.030f, 0.028f, 8, 0.74f, 0.55f, 0.26f)
                m.addBox(0f, 0.012f, 0.022f, 0.010f, 0.014f, 0.004f, 1.0f, 0.78f, 0.32f, 0.95f)
            }
            AssetType.CUSTOM_MONUMENT -> {
                m.addBox(0f, 0.006f, 0f, 0.044f, 0.014f, 0.044f, 0.32f, 0.38f, 0.48f)
                m.addCone(0f, 0.013f, 0f, 0.020f, 0.090f, 4, 0.30f, 0.88f, 0.96f, 0.78f)
            }
        }
        return m.build(type)
    }
}
