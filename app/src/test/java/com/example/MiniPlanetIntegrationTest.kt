package com.example

import android.content.Context
import android.graphics.Bitmap
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.db.PlanetDatabase
import com.example.data.local.storage.WorldFileStorage
import com.example.data.repository.PlanetRepository
import com.example.domain.model.AssetType
import com.example.domain.model.LightingConfig
import com.example.domain.model.PlacedObject
import com.example.domain.model.PlanetGenerationConfig
import com.example.domain.model.PlanetStyle
import com.example.domain.model.RenderQuality
import com.example.domain.model.WaterConfig
import com.example.domain.model.WeatherConfig
import com.example.domain.model.WeatherType
import com.example.engine.mesh.CubeSphereTerrain
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MiniPlanetIntegrationTest {

    private lateinit var context: Context
    private lateinit var db: PlanetDatabase
    private lateinit var storage: WorldFileStorage
    private lateinit var repository: PlanetRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, PlanetDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        storage = WorldFileStorage(context)
        repository = PlanetRepository(context, db.planetDao(), storage)
    }

    @After
    fun teardown() {
        db.close()
        storage.worldsRootDir.deleteRecursively()
    }

    @Test
    fun `full offline world creation, edit, save, reload, and zip backup roundtrip`() = runTest {
        val config = PlanetGenerationConfig(
            seed = 777111L,
            style = PlanetStyle.FANTASY,
            terrainHeight = 0.28f
        )
        val (initialSnapshot, heights) = repository.createNewSnapshot("Nebula Terra", config, RenderQuality.LOW)

        // Simulate terrain modification + water + weather + lighting + placed object
        heights[0] = 0.42f
        val editedSnapshot = initialSnapshot.copy(
            waterConfig = WaterConfig(enabled = true, waterLevel = 0.05f, waveHeight = 0.8f),
            weatherConfig = WeatherConfig(weatherType = WeatherType.SNOW, intensity = 0.75f),
            lightingConfig = LightingConfig(timeOfDayHours = 18.5f, atmosphereGlow = 0.9f),
            objects = listOf(
                PlacedObject(assetType = AssetType.CUSTOM_MONUMENT, nx = 0f, ny = 1f, nz = 0f, scale = 1.4f),
                PlacedObject(assetType = AssetType.FOREST_CLUSTER, nx = 1f, ny = 0f, nz = 0f)
            )
        )

        val thumb = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        repository.saveProject(editedSnapshot, heights, triangleCount = 6912, thumbnail = thumb, isAutosave = false)

        val dbRecord = repository.getProjectById(editedSnapshot.id)
        assertNotNull(dbRecord)
        assertEquals("Nebula Terra", dbRecord!!.name)
        assertEquals(2, dbRecord.objectCount)

        // Reopen saved world
        val reloaded = repository.loadProject(editedSnapshot.id, preferAutosave = false)
        assertNotNull(reloaded)
        assertEquals(editedSnapshot.weatherConfig.weatherType, reloaded!!.snapshot.weatherConfig.weatherType)
        assertEquals(editedSnapshot.lightingConfig.timeOfDayHours, reloaded.snapshot.lightingConfig.timeOfDayHours, 1e-4f)
        assertEquals(2, reloaded.snapshot.objects.size)
        assertArrayEquals(heights, reloaded.heights, 1e-6f)

        // Export .miniplanet ZIP backup & re-import
        val zipBytes = ByteArrayOutputStream().use { out ->
            repository.exportZipBackup(reloaded.snapshot, reloaded.heights, out)
            out.toByteArray()
        }
        assertTrue(zipBytes.isNotEmpty())

        val importResult = repository.importZipBackup(ByteArrayInputStream(zipBytes))
        assertTrue(importResult.isSuccess)
        val imported = importResult.getOrThrow()
        assertTrue(imported.snapshot.name.contains("Nebula Terra"))
        assertEquals(2, imported.snapshot.objects.size)
        assertArrayEquals(heights, imported.heights, 1e-6f)
    }

    @Test
    fun `autosave crash recovery and corrupted backup handling`() = runTest {
        val (snap, heights) = repository.createNewSnapshot("Volcania", PlanetGenerationConfig(style = PlanetStyle.VOLCANIC), RenderQuality.LOW)
        repository.saveProject(snap, heights, triangleCount = 6912, isAutosave = true)

        val candidate = repository.getLatestAutosave()
        assertNotNull(candidate)
        assertTrue(candidate!!.hasAutosave)

        val recovered = repository.loadProject(snap.id, preferAutosave = true)
        assertNotNull(recovered)
        assertTrue(recovered!!.recoveredFromAutosave)

        // Corrupted ZIP input returns failure gracefully without throwing
        val badImport = repository.importZipBackup(ByteArrayInputStream("not-a-valid-zip".toByteArray()))
        assertTrue(badImport.isFailure)

        // Missing world ID returns null cleanly
        assertNull(repository.loadProject("non-existent-id"))
    }
}
