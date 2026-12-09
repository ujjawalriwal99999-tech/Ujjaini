package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.example.data.local.db.PlanetDao
import com.example.data.local.db.PlanetProjectEntity
import com.example.data.local.storage.LoadedWorldBundle
import com.example.data.local.storage.StorageOverview
import com.example.data.local.storage.WorldFileStorage
import com.example.domain.model.DefaultMaterials
import com.example.domain.model.LightingConfig
import com.example.domain.model.PlacedObject
import com.example.domain.model.PlanetGenerationConfig
import com.example.domain.model.PlanetStyle
import com.example.domain.model.PlanetWorldSnapshot
import com.example.domain.model.RenderQuality
import com.example.domain.model.WaterConfig
import com.example.domain.model.WeatherConfig
import com.example.engine.export.GlbExporter
import com.example.engine.export.ImageExportFormat
import com.example.engine.export.ImageExporter
import com.example.engine.mesh.CubeSphereTerrain
import com.example.engine.mesh.PlanetMeshBuffers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

class PlanetRepository(
    private val context: Context,
    private val dao: PlanetDao,
    val storage: WorldFileStorage
) {
    val allProjects: Flow<List<PlanetProjectEntity>> = dao.observeAllProjects()
    val recentProjects: Flow<List<PlanetProjectEntity>> = dao.observeRecentProjects(6)

    suspend fun getProjectById(id: String): PlanetProjectEntity? = withContext(Dispatchers.IO) {
        dao.getProjectById(id)
    }

    suspend fun getLatestAutosave(): PlanetProjectEntity? = withContext(Dispatchers.IO) {
        dao.getLatestAutosaveProject()
    }

    fun createNewSnapshot(
        name: String,
        config: PlanetGenerationConfig,
        quality: RenderQuality
    ): Pair<PlanetWorldSnapshot, FloatArray> {
        val now = System.currentTimeMillis()
        val res = quality.faceResolution
        val heights = CubeSphereTerrain.generateHeightData(res, config)
        val snapshot = PlanetWorldSnapshot(
            id = UUID.randomUUID().toString(),
            name = name.ifBlank { "${config.style.displayName} World" },
            createdAt = now,
            updatedAt = now,
            resolution = res,
            generationConfig = config,
            waterConfig = WaterConfig(
                enabled = true,
                waterLevel = config.style.defaultWaterLevel,
                shallowColorHex = config.style.defaultWaterShallowHex,
                deepColorHex = config.style.defaultWaterDeepHex
            ),
            weatherConfig = WeatherConfig(),
            lightingConfig = LightingConfig(
                skyColorHex = config.style.defaultSkyHex,
                atmosphereColorHex = config.style.defaultAtmosphereHex
            ),
            materials = DefaultMaterials.forStyle(config.style),
            objects = emptyList()
        )
        return snapshot to heights
    }

    suspend fun saveProject(
        snapshot: PlanetWorldSnapshot,
        heights: FloatArray,
        triangleCount: Int,
        thumbnail: Bitmap? = null,
        isAutosave: Boolean = false
    ) = withContext(Dispatchers.IO) {
        val updated = snapshot.copy(updatedAt = System.currentTimeMillis())
        val bytes = storage.saveWorld(updated, heights, thumbnail, isAutosave)
        val thumbPath = storage.thumbnailPathIfExists(updated.id)
        dao.upsertProject(
            PlanetProjectEntity(
                id = updated.id,
                name = updated.name,
                style = updated.generationConfig.style.name,
                shape = updated.generationConfig.shape.name,
                seed = updated.generationConfig.seed,
                resolution = updated.resolution,
                objectCount = updated.objects.size,
                triangleCount = triangleCount,
                storageBytes = bytes,
                worldDirPath = storage.worldDir(updated.id).absolutePath,
                thumbnailPath = thumbPath,
                hasAutosave = isAutosave,
                createdAt = updated.createdAt,
                updatedAt = updated.updatedAt
            )
        )
    }

    suspend fun loadProject(id: String, preferAutosave: Boolean = true): LoadedWorldBundle? =
        withContext(Dispatchers.IO) {
            storage.loadWorld(id, preferAutosave)
        }

    suspend fun discardAutosave(id: String) = withContext(Dispatchers.IO) {
        storage.discardAutosave(id)
        val existing = dao.getProjectById(id)
        if (existing != null) {
            dao.upsertProject(existing.copy(hasAutosave = false))
        }
    }

    suspend fun renameProject(id: String, newName: String) = withContext(Dispatchers.IO) {
        val loaded = storage.loadWorld(id, preferAutosave = false)
        if (loaded != null) {
            val renamed = loaded.snapshot.copy(name = newName, updatedAt = System.currentTimeMillis())
            storage.saveWorld(renamed, loaded.heights, isAutosave = false)
        }
        dao.renameProject(id, newName, System.currentTimeMillis())
    }

    suspend fun duplicateProject(id: String): PlanetProjectEntity? = withContext(Dispatchers.IO) {
        val loaded = storage.loadWorld(id, preferAutosave = false) ?: return@withContext null
        val now = System.currentTimeMillis()
        val copySnapshot = loaded.snapshot.copy(
            id = UUID.randomUUID().toString(),
            name = "${loaded.snapshot.name} Copy",
            createdAt = now,
            updatedAt = now
        )
        val bytes = storage.saveWorld(copySnapshot, loaded.heights, isAutosave = false)
        val entity = PlanetProjectEntity(
            id = copySnapshot.id,
            name = copySnapshot.name,
            style = copySnapshot.generationConfig.style.name,
            shape = copySnapshot.generationConfig.shape.name,
            seed = copySnapshot.generationConfig.seed,
            resolution = copySnapshot.resolution,
            objectCount = copySnapshot.objects.size,
            triangleCount = 6 * copySnapshot.resolution * copySnapshot.resolution * 2,
            storageBytes = bytes,
            worldDirPath = storage.worldDir(copySnapshot.id).absolutePath,
            thumbnailPath = null,
            hasAutosave = false,
            createdAt = now,
            updatedAt = now
        )
        dao.upsertProject(entity)
        entity
    }

    suspend fun deleteProject(id: String) = withContext(Dispatchers.IO) {
        storage.deleteWorldFiles(id)
        dao.deleteProjectById(id)
    }

    suspend fun exportZipBackup(
        snapshot: PlanetWorldSnapshot,
        heights: FloatArray,
        outStream: OutputStream
    ) = withContext(Dispatchers.IO) {
        storage.exportWorldZipBackup(snapshot, heights, outStream)
    }

    suspend fun importZipBackup(inputStream: InputStream): Result<LoadedWorldBundle> =
        withContext(Dispatchers.IO) {
            val bundle = storage.importWorldZipBackup(inputStream)
                ?: return@withContext Result.failure(IllegalArgumentException("Corrupted or invalid .miniplanet backup"))
            val triCount = 6 * bundle.snapshot.resolution * bundle.snapshot.resolution * 2
            saveProject(bundle.snapshot, bundle.heights, triCount, isAutosave = false)
            Result.success(bundle)
        }

    suspend fun exportGlbToStream(
        snapshot: PlanetWorldSnapshot,
        heights: FloatArray,
        meshBuffers: PlanetMeshBuffers,
        outStream: OutputStream
    ) = withContext(Dispatchers.IO) {
        val bytes = GlbExporter.buildGlbBytes(
            planetName = snapshot.name,
            terrainMesh = meshBuffers,
            heights = heights,
            resolution = snapshot.resolution,
            config = snapshot.generationConfig,
            waterConfig = snapshot.waterConfig,
            objects = snapshot.objects
        )
        outStream.write(bytes)
        outStream.flush()
    }

    suspend fun exportImageToGallery(
        bitmap: Bitmap,
        name: String,
        format: ImageExportFormat
    ): Result<Uri> = withContext(Dispatchers.IO) {
        ImageExporter.saveBitmapToGallery(context, bitmap, name, format)
    }

    suspend fun getStorageOverview(worldsCount: Int): StorageOverview = withContext(Dispatchers.IO) {
        storage.getStorageOverview(worldsCount)
    }

    suspend fun clearExportsCache(): Long = withContext(Dispatchers.IO) {
        storage.clearExportsCache()
    }
}
