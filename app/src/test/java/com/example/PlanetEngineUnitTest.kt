package com.example

import com.example.domain.model.AssetType
import com.example.domain.model.BrushFalloff
import com.example.domain.model.DefaultMaterials
import com.example.domain.model.MaterialSlot
import com.example.domain.model.PlacedObject
import com.example.domain.model.PlanetGenerationConfig
import com.example.domain.model.PlanetShape
import com.example.domain.model.PlanetStyle
import com.example.domain.model.TerrainBrushSettings
import com.example.domain.model.TerrainBrushType
import com.example.domain.model.WaterConfig
import com.example.engine.assets.LocalAssetMeshGenerator
import com.example.engine.export.GlbExporter
import com.example.engine.mesh.CubeSphereTerrain
import com.example.engine.mesh.PlanetMeshBuffers
import com.example.engine.noise.ProceduralNoise3D
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sqrt

class PlanetEngineUnitTest {

    @Test
    fun `procedural noise is deterministic for identical seed`() {
        val a = ProceduralNoise3D(12345L)
        val b = ProceduralNoise3D(12345L)
        for (i in 0..20) {
            val x = i * 0.37f
            val y = i * -0.21f
            val z = i * 0.53f
            assertEquals(a.fbm(x, y, z), b.fbm(x, y, z), 1e-6f)
            assertEquals(a.ridged(x, y, z), b.ridged(x, y, z), 1e-6f)
        }
    }

    @Test
    fun `terrain generation produces valid vertex count and bounded heights`() {
        val res = 24
        val cfg = PlanetGenerationConfig(seed = 998877L, style = PlanetStyle.EARTH_LIKE)
        val heights = CubeSphereTerrain.generateHeightData(res, cfg)
        assertEquals(6 * (res + 1) * (res + 1), heights.size)
        for (h in heights) {
            assertTrue("Height out of range: $h", h in -0.5f..0.7f)
        }

        val heights2 = CubeSphereTerrain.generateHeightData(res, cfg)
        assertArrayEquals(heights, heights2, 1e-6f)
    }

    @Test
    fun `mesh builder computes normalized normals and accurate triangle count`() {
        val res = 16
        val cfg = PlanetGenerationConfig(shape = PlanetShape.SPHERE)
        val dirs = CubeSphereTerrain.generateUnitSphereDirections(res, cfg.shape)
        val seams = CubeSphereTerrain.buildSeamGroups(res, dirs)
        val heights = CubeSphereTerrain.generateHeightData(res, cfg)
        val mats = DefaultMaterials.forStyle(cfg.style).associateBy { it.slot }

        val mesh = CubeSphereTerrain.buildMesh(res, dirs, heights, seams, cfg, WaterConfig(), mats)
        assertEquals(6 * res * res * 2, mesh.triangleCount)
        assertEquals(CubeSphereTerrain.vertexCountForResolution(res), mesh.vertexCount)

        for (i in 0 until mesh.vertexCount) {
            val base = i * PlanetMeshBuffers.FLOATS_PER_VERTEX
            val nx = mesh.vertexData[base + 3]
            val ny = mesh.vertexData[base + 4]
            val nz = mesh.vertexData[base + 5]
            val len = sqrt(nx * nx + ny * ny + nz * nz)
            assertTrue("Normal not unit length: $len", abs(len - 1f) < 0.02f)
        }
    }

    @Test
    fun `sculpting brush modifies terrain and preserves watertight seams`() {
        val res = 16
        val cfg = PlanetGenerationConfig()
        val dirs = CubeSphereTerrain.generateUnitSphereDirections(res, cfg.shape)
        val seams = CubeSphereTerrain.buildSeamGroups(res, dirs)
        val heights = CubeSphereTerrain.generateHeightData(res, cfg)
        val beforeAvg = heights.average()

        val modified = CubeSphereTerrain.applyBrush(
            res = res,
            dirs = dirs,
            heights = heights,
            seamGroups = seams,
            hitNx = 1f,
            hitNy = 0f,
            hitNz = 0f,
            brush = TerrainBrushSettings(TerrainBrushType.RAISE, size = 0.35f, strength = 0.8f, falloff = BrushFalloff.SMOOTH),
            strokeSeed = 1L
        )
        assertTrue(modified)
        assertTrue(heights.average() > beforeAvg)

        // Verify all shared cube-edge vertices remain identical
        for (group in seams) {
            val expected = heights[group[0]]
            for (idx in group) {
                assertEquals(expected, heights[idx], 1e-5f)
            }
        }
    }

    @Test
    fun `raycast hits sculpted planet sphere and local asset meshes build cleanly`() {
        val res = 16
        val cfg = PlanetGenerationConfig()
        val heights = CubeSphereTerrain.generateHeightData(res, cfg)
        val hit = CubeSphereTerrain.raycastPlanet(
            rayOrigin = floatArrayOf(0f, 0f, 3.2f),
            rayDir = floatArrayOf(0f, 0f, -1f),
            planetScale = 1f,
            res = res,
            heights = heights,
            waterLevel = 0.02f
        )
        assertNotNull(hit)
        assertTrue(hit!!.nz > 0.9f)

        for (type in AssetType.entries) {
            val assetMesh = LocalAssetMeshGenerator.getMesh(type)
            assertTrue("Asset $type should have triangles", assetMesh.triangleCount > 0)
        }
    }

    @Test
    fun `material presets and glb binary export produce valid gltf2 header`() {
        for (style in PlanetStyle.entries) {
            val mats = DefaultMaterials.forStyle(style)
            assertEquals(MaterialSlot.entries.size, mats.size)
        }

        val res = 12
        val cfg = PlanetGenerationConfig()
        val dirs = CubeSphereTerrain.generateUnitSphereDirections(res, cfg.shape)
        val seams = CubeSphereTerrain.buildSeamGroups(res, dirs)
        val heights = CubeSphereTerrain.generateHeightData(res, cfg)
        val mats = DefaultMaterials.forStyle(cfg.style).associateBy { it.slot }
        val water = WaterConfig(enabled = true, waterLevel = 0.02f)
        val mesh = CubeSphereTerrain.buildMesh(res, dirs, heights, seams, cfg, water, mats)

        val glb = GlbExporter.buildGlbBytes(
            planetName = "TestWorld",
            terrainMesh = mesh,
            heights = heights,
            resolution = res,
            config = cfg,
            waterConfig = water,
            objects = listOf(
                PlacedObject(assetType = AssetType.PINE_TREE, nx = 0f, ny = 1f, nz = 0f),
                PlacedObject(assetType = AssetType.HOUSE, nx = 1f, ny = 0f, nz = 0f)
            )
        )

        val buf = ByteBuffer.wrap(glb).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(0x46546C67, buf.int) // "glTF" magic
        assertEquals(2, buf.int)          // glTF 2.0 version
        assertEquals(glb.size, buf.int)   // exact byte length
    }
}
