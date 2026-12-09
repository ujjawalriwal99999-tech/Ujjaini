package com.example.ui.viewmodel

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.db.PlanetDatabase
import com.example.data.local.db.PlanetProjectEntity
import com.example.data.local.prefs.AppPreferences
import com.example.data.local.prefs.SettingsRepository
import com.example.data.local.storage.StorageOverview
import com.example.data.local.storage.WorldFileStorage
import com.example.data.repository.PlanetRepository
import com.example.domain.model.AssetCategory
import com.example.domain.model.AssetType
import com.example.domain.model.BrushFalloff
import com.example.domain.model.CameraPreset
import com.example.domain.model.DefaultMaterials
import com.example.domain.model.EditorToolTab
import com.example.domain.model.LightingConfig
import com.example.domain.model.MaterialProperties
import com.example.domain.model.MaterialSlot
import com.example.domain.model.PlacedObject
import com.example.domain.model.PlanetGenerationConfig
import com.example.domain.model.PlanetStyle
import com.example.domain.model.PlanetWorldSnapshot
import com.example.domain.model.RenderQuality
import com.example.domain.model.TerrainBrushSettings
import com.example.domain.model.TerrainBrushType
import com.example.domain.model.WaterConfig
import com.example.domain.model.WeatherConfig
import com.example.engine.export.ImageExportFormat
import com.example.engine.mesh.CubeSphereTerrain
import com.example.engine.mesh.PlanetMeshBuffers
import com.example.engine.render.PlanetGlRenderer
import com.example.engine.render.RenderTelemetry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.util.UUID
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

enum class NatureToolMode { TAP_PLACE, BRUSH_PAINT, SELECT_EDIT }
enum class BuildingToolMode { TAP_PLACE, SELECT_EDIT }

data class EditorUiState(
    val snapshot: PlanetWorldSnapshot,
    val activeTab: EditorToolTab = EditorToolTab.CAMERA,
    val brushSettings: TerrainBrushSettings = TerrainBrushSettings(),
    val natureMode: NatureToolMode = NatureToolMode.TAP_PLACE,
    val selectedNatureAsset: AssetType = AssetType.PINE_TREE,
    val vegetationPaintDensity: Int = 5,
    val vegetationScaleVariance: Float = 0.25f,
    val buildingMode: BuildingToolMode = BuildingToolMode.TAP_PLACE,
    val selectedBuildingAsset: AssetType = AssetType.HOUSE,
    val gridSnapEnabled: Boolean = false,
    val selectedObjectId: String? = null,
    val selectedMaterialSlot: MaterialSlot = MaterialSlot.GRASS,
    val isFullscreenPreview: Boolean = false,
    val isBeforeComparisonActive: Boolean = false,
    val isGenerating: Boolean = false,
    val hasUnsavedChanges: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val statusBanner: String? = null,
    val errorBanner: String? = null
)

class MiniPlanetViewModel(application: Application) : AndroidViewModel(application) {

    private val database = PlanetDatabase.getInstance(application)
    private val storage = WorldFileStorage(application)
    val settingsRepo = SettingsRepository(application)
    val repository = PlanetRepository(application, database.planetDao(), storage)

    val preferences: StateFlow<AppPreferences> = settingsRepo.preferencesFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        AppPreferences()
    )

    val allProjects: StateFlow<List<PlanetProjectEntity>> = repository.allProjects.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val recentProjects: StateFlow<List<PlanetProjectEntity>> = repository.recentProjects.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    private val _telemetry = MutableStateFlow(RenderTelemetry())
    val telemetry: StateFlow<RenderTelemetry> = _telemetry.asStateFlow()

    private val _storageOverview = MutableStateFlow(storage.getStorageOverview(0))
    val storageOverview: StateFlow<StorageOverview> = _storageOverview.asStateFlow()

    private val _crashRecoveryCandidate = MutableStateFlow<PlanetProjectEntity?>(null)
    val crashRecoveryCandidate: StateFlow<PlanetProjectEntity?> = _crashRecoveryCandidate.asStateFlow()

    private val _capturedExportPreview = MutableStateFlow<Bitmap?>(null)
    val capturedExportPreview: StateFlow<Bitmap?> = _capturedExportPreview.asStateFlow()

    private val _exportStatus = MutableStateFlow<String?>(null)
    val exportStatus: StateFlow<String?> = _exportStatus.asStateFlow()

    private val _isExporting = MutableStateFlow(false)
    val isExporting: StateFlow<Boolean> = _isExporting.asStateFlow()

    // Active world geometry buffers (kept off Compose state tree for speed)
    private var activeHeights: FloatArray = FloatArray(0)
    private var beforeComparisonHeights: FloatArray = FloatArray(0)
    private var cachedDirs: FloatArray = FloatArray(0)
    private var cachedDirsRes: Int = -1
    private var cachedDirsShape: String = ""
    private var cachedSeamGroups: List<IntArray> = emptyList()
    private var latestMeshBuffers: PlanetMeshBuffers? = null

    private val undoStack = ArrayDeque<Pair<FloatArray, List<PlacedObject>>>()
    private val redoStack = ArrayDeque<Pair<FloatArray, List<PlacedObject>>>()
    private var strokeUndoCaptured = false
    private var strokeCounter = 100L
    private var activePaintCount = 0

    private val initialPair = repository.createNewSnapshot(
        name = "Terra Prime",
        config = PlanetGenerationConfig(),
        quality = RenderQuality.MEDIUM
    )

    private val _editorState = MutableStateFlow(EditorUiState(snapshot = initialPair.first))
    val editorState: StateFlow<EditorUiState> = _editorState.asStateFlow()

    private val _creationConfig = MutableStateFlow(PlanetGenerationConfig())
    val creationConfig: StateFlow<PlanetGenerationConfig> = _creationConfig.asStateFlow()

    private val _creationName = MutableStateFlow("Terra Prime")
    val creationName: StateFlow<String> = _creationName.asStateFlow()

    val renderer = PlanetGlRenderer(
        onTelemetryUpdated = { t -> _telemetry.value = t },
        onLightingCycleTick = { deltaHours ->
            val current = _editorState.value.snapshot.lightingConfig
            if (current.autoCycle) {
                val next = (current.timeOfDayHours + deltaHours) % 24f
                updateLighting(current.copy(timeOfDayHours = next), markDirty = false)
            }
        }
    )

    private var meshBuildJob: Job? = null
    private var autosaveJob: Job? = null

    init {
        activeHeights = initialPair.second
        beforeComparisonHeights = activeHeights.copyOf()
        rebuildMeshAsync(immediate = true)
        checkLowMemoryDevice()
        refreshStorageOverview()
        checkCrashRecovery()
        startAutosaveLoop()
    }

    private fun checkLowMemoryDevice() {
        val am = getApplication<Application>().getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        if (memInfo.lowMemory || (memInfo.totalMem in 1L until 2_200_000_000L)) {
            viewModelScope.launch {
                settingsRepo.setRenderQuality(RenderQuality.LOW)
            }
        }
    }

    private fun checkCrashRecovery() {
        viewModelScope.launch {
            val candidate = repository.getLatestAutosave()
            if (candidate != null && storage.hasAutosave(candidate.id)) {
                _crashRecoveryCandidate.value = candidate
            }
        }
    }

    fun dismissCrashRecovery(discardFiles: Boolean) {
        val candidate = _crashRecoveryCandidate.value ?: return
        _crashRecoveryCandidate.value = null
        if (discardFiles) {
            viewModelScope.launch { repository.discardAutosave(candidate.id) }
        }
    }

    fun recoverCrashSession(onLoaded: () -> Unit) {
        val candidate = _crashRecoveryCandidate.value ?: return
        _crashRecoveryCandidate.value = null
        loadWorldIntoEditor(candidate.id, preferAutosave = true, onLoaded = onLoaded)
    }

    fun refreshStorageOverview() {
        viewModelScope.launch {
            _storageOverview.value = repository.getStorageOverview(allProjects.value.size)
        }
    }

    private fun startAutosaveLoop() {
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            while (isActive) {
                val prefs = preferences.value
                delay(prefs.autoSaveIntervalSec * 1000L)
                if (prefs.autoSaveEnabled && _editorState.value.hasUnsavedChanges) {
                    val snap = _editorState.value.snapshot
                    val heightsCopy = activeHeights.copyOf()
                    val tris = latestMeshBuffers?.triangleCount ?: (6 * snap.resolution * snap.resolution * 2)
                    repository.saveProject(snap, heightsCopy, tris, thumbnail = null, isAutosave = true)
                    refreshStorageOverview()
                }
            }
        }
    }

    private fun ensureGeometryCache(res: Int, config: PlanetGenerationConfig) {
        if (cachedDirsRes != res || cachedDirsShape != config.shape.name) {
            cachedDirs = CubeSphereTerrain.generateUnitSphereDirections(res, config.shape)
            cachedSeamGroups = CubeSphereTerrain.buildSeamGroups(res, cachedDirs)
            cachedDirsRes = res
            cachedDirsShape = config.shape.name
        }
    }

    private fun rebuildMeshAsync(immediate: Boolean = false) {
        meshBuildJob?.cancel()
        meshBuildJob = viewModelScope.launch(Dispatchers.Default) {
            try {
                val state = _editorState.value
                val snap = state.snapshot
                val res = snap.resolution
                ensureGeometryCache(res, snap.generationConfig)
                val heightsToRender = if (state.isBeforeComparisonActive && beforeComparisonHeights.size == activeHeights.size) {
                    beforeComparisonHeights
                } else {
                    activeHeights
                }
                val matMap = snap.materials.associateBy { it.slot }
                val mesh = CubeSphereTerrain.buildMesh(
                    res = res,
                    dirs = cachedDirs,
                    heights = heightsToRender,
                    seamGroups = cachedSeamGroups,
                    config = snap.generationConfig,
                    waterConfig = snap.waterConfig,
                    materials = matMap
                )
                latestMeshBuffers = mesh
                renderer.updateScene(
                    resolution = res,
                    heights = heightsToRender,
                    meshBuffers = mesh,
                    config = snap.generationConfig,
                    water = snap.waterConfig,
                    weather = snap.weatherConfig,
                    lighting = snap.lightingConfig,
                    materials = matMap,
                    objects = snap.objects,
                    quality = preferences.value.renderQuality
                )
            } catch (oom: OutOfMemoryError) {
                withContext(Dispatchers.Main) {
                    setRenderQuality(RenderQuality.LOW)
                    _editorState.update { it.copy(errorBanner = "Low memory: switched mesh to Low Quality") }
                }
            }
        }
    }

    private fun pushRendererSceneOnly() {
        val state = _editorState.value
        val snap = state.snapshot
        val matMap = snap.materials.associateBy { it.slot }
        renderer.selectedObjectId = state.selectedObjectId
        renderer.updateScene(
            resolution = snap.resolution,
            heights = activeHeights,
            meshBuffers = null,
            config = snap.generationConfig,
            water = snap.waterConfig,
            weather = snap.weatherConfig,
            lighting = snap.lightingConfig,
            materials = matMap,
            objects = snap.objects,
            quality = preferences.value.renderQuality
        )
    }

    // --- Planet Creation & Templates ---

    fun setCreationConfig(config: PlanetGenerationConfig) {
        _creationConfig.value = config
    }

    fun setCreationName(name: String) {
        _creationName.value = name
    }

    fun applyStyleTemplateToCreation(style: PlanetStyle) {
        _creationName.value = "${style.displayName} Planet"
        _creationConfig.value = _creationConfig.value.copy(
            style = style,
            landOceanRatio = when (style) {
                PlanetStyle.OCEAN -> 0.28f
                PlanetStyle.DESERT -> 0.82f
                PlanetStyle.ICE -> 0.65f
                else -> 0.54f
            }
        )
        previewCreationConfigLive()
    }

    fun previewCreationConfigLive() {
        val cfg = _creationConfig.value
        val name = _creationName.value
        val quality = preferences.value.renderQuality
        viewModelScope.launch(Dispatchers.Default) {
            _editorState.update { it.copy(isGenerating = true) }
            val (snap, heights) = repository.createNewSnapshot(name, cfg, quality)
            activeHeights = heights
            beforeComparisonHeights = heights.copyOf()
            undoStack.clear()
            redoStack.clear()
            _editorState.update {
                EditorUiState(
                    snapshot = snap,
                    gridSnapEnabled = preferences.value.defaultGridSnap,
                    isGenerating = false
                )
            }
            rebuildMeshAsync(immediate = true)
        }
    }

    fun createNewPlanetAndEnterEditor(
        name: String = _creationName.value,
        config: PlanetGenerationConfig = _creationConfig.value,
        onReady: () -> Unit
    ) {
        viewModelScope.launch(Dispatchers.Default) {
            _editorState.update { it.copy(isGenerating = true) }
            val quality = preferences.value.renderQuality
            val (snap, heights) = repository.createNewSnapshot(name, config, quality)
            activeHeights = heights
            beforeComparisonHeights = heights.copyOf()
            undoStack.clear()
            redoStack.clear()
            _editorState.update {
                EditorUiState(
                    snapshot = snap,
                    gridSnapEnabled = preferences.value.defaultGridSnap,
                    isGenerating = false,
                    hasUnsavedChanges = true
                )
            }
            rebuildMeshAsync(immediate = true)
            withContext(Dispatchers.Main) {
                renderer.cameraYawDeg = CameraPreset.DEFAULT.yawDeg
                renderer.cameraPitchDeg = CameraPreset.DEFAULT.pitchDeg
                renderer.cameraDistance = CameraPreset.DEFAULT.distance
                renderer.panX = 0f
                renderer.panY = 0f
                onReady()
            }
        }
    }

    fun regenerateActiveTerrainPreservingSettings(newSeed: Long? = null) {
        val currentSnap = _editorState.value.snapshot
        val updatedConfig = currentSnap.generationConfig.copy(
            seed = newSeed ?: Random.nextLong(10000L, 999999L)
        )
        pushUndoState()
        viewModelScope.launch(Dispatchers.Default) {
            _editorState.update { it.copy(isGenerating = true) }
            val newHeights = CubeSphereTerrain.generateHeightData(currentSnap.resolution, updatedConfig)
            activeHeights = newHeights
            _editorState.update {
                it.copy(
                    snapshot = it.snapshot.copy(generationConfig = updatedConfig),
                    isGenerating = false,
                    hasUnsavedChanges = true,
                    statusBanner = "Regenerated terrain (Seed ${updatedConfig.seed})"
                )
            }
            rebuildMeshAsync()
        }
    }

    fun loadWorldIntoEditor(id: String, preferAutosave: Boolean = true, onLoaded: () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            _editorState.update { it.copy(isGenerating = true, errorBanner = null) }
            val bundle = repository.loadProject(id, preferAutosave)
            if (bundle == null) {
                _editorState.update {
                    it.copy(isGenerating = false, errorBanner = "Failed to load world: files missing or corrupted.")
                }
                return@launch
            }
            activeHeights = bundle.heights
            beforeComparisonHeights = bundle.heights.copyOf()
            undoStack.clear()
            redoStack.clear()
            _editorState.update {
                EditorUiState(
                    snapshot = bundle.snapshot,
                    gridSnapEnabled = preferences.value.defaultGridSnap,
                    isGenerating = false,
                    hasUnsavedChanges = bundle.recoveredFromAutosave,
                    statusBanner = if (bundle.recoveredFromAutosave) "Recovered autosaved session" else null
                )
            }
            rebuildMeshAsync(immediate = true)
            withContext(Dispatchers.Main) { onLoaded() }
        }
    }

    // --- Editor Navigation & Camera ---

    fun selectEditorTab(tab: EditorToolTab) {
        renderer.brushActive = false
        _editorState.update { it.copy(activeTab = tab, statusBanner = null) }
    }

    fun applyCameraPreset(preset: CameraPreset) {
        renderer.cameraYawDeg = preset.yawDeg
        renderer.cameraPitchDeg = preset.pitchDeg
        renderer.cameraDistance = preset.distance
        renderer.panX = 0f
        renderer.panY = 0f
    }

    fun toggleFullscreenPreview() {
        _editorState.update { it.copy(isFullscreenPreview = !it.isFullscreenPreview) }
    }

    fun toggleBeforeAfterComparison() {
        _editorState.update { it.copy(isBeforeComparisonActive = !it.isBeforeComparisonActive) }
        rebuildMeshAsync()
    }

    fun toggleAutoSpin(enabled: Boolean) {
        renderer.autoSpinPlanet = enabled
    }

    // --- Terrain Sculpting ---

    fun updateBrushSettings(settings: TerrainBrushSettings) {
        _editorState.update { it.copy(brushSettings = settings) }
        renderer.brushRadiusRad = settings.size
    }

    fun isViewportBrushInteractive(): Boolean {
        val st = _editorState.value
        return when (st.activeTab) {
            EditorToolTab.TERRAIN -> true
            EditorToolTab.WATER -> st.brushSettings.brushType == TerrainBrushType.RIVER_CARVE
            EditorToolTab.NATURE -> st.natureMode == NatureToolMode.BRUSH_PAINT
            else -> false
        }
    }

    fun onViewportTouchDown(x: Float, y: Float) {
        strokeUndoCaptured = false
        strokeCounter++
        activePaintCount = 0
        handleBrushAtScreenPoint(x, y)
    }

    fun onViewportTouchMove(x: Float, y: Float) {
        handleBrushAtScreenPoint(x, y)
    }

    fun onViewportTouchUp() {
        renderer.brushActive = false
        strokeUndoCaptured = false
    }

    private fun handleBrushAtScreenPoint(x: Float, y: Float) {
        val state = _editorState.value
        val ray = renderer.screenTouchToWorldRay(x, y) ?: return
        val snap = state.snapshot
        val hit = CubeSphereTerrain.raycastPlanet(
            rayOrigin = ray.first,
            rayDir = ray.second,
            planetScale = snap.generationConfig.planetSize,
            res = snap.resolution,
            heights = activeHeights,
            waterLevel = if (snap.waterConfig.enabled) snap.waterConfig.waterLevel else null
        ) ?: run {
            renderer.brushActive = false
            return
        }

        if (state.activeTab == EditorToolTab.NATURE && state.natureMode == NatureToolMode.BRUSH_PAINT) {
            renderer.brushActive = true
            renderer.brushDir = floatArrayOf(hit.nx, hit.ny, hit.nz)
            renderer.brushRadiusRad = state.brushSettings.size
            renderer.brushColor = floatArrayOf(0.20f, 0.84f, 0.60f)
            paintVegetationAt(hit.nx, hit.ny, hit.nz)
            return
        }

        val brush = if (state.activeTab == EditorToolTab.WATER) {
            state.brushSettings.copy(brushType = TerrainBrushType.RIVER_CARVE)
        } else {
            state.brushSettings
        }

        renderer.brushActive = true
        renderer.brushDir = floatArrayOf(hit.nx, hit.ny, hit.nz)
        renderer.brushRadiusRad = brush.size
        renderer.brushColor = when (brush.brushType) {
            TerrainBrushType.LOWER, TerrainBrushType.VALLEY, TerrainBrushType.RIVER_CARVE -> floatArrayOf(0.98f, 0.45f, 0.52f)
            TerrainBrushType.MOUNTAIN, TerrainBrushType.ISLAND -> floatArrayOf(0.96f, 0.72f, 0.24f)
            else -> floatArrayOf(0.22f, 0.74f, 0.97f)
        }

        if (!strokeUndoCaptured) {
            pushUndoState()
            strokeUndoCaptured = true
        }
        ensureGeometryCache(snap.resolution, snap.generationConfig)
        val changed = CubeSphereTerrain.applyBrush(
            res = snap.resolution,
            dirs = cachedDirs,
            heights = activeHeights,
            seamGroups = cachedSeamGroups,
            hitNx = hit.nx,
            hitNy = hit.ny,
            hitNz = hit.nz,
            brush = brush,
            strokeSeed = strokeCounter
        )
        if (changed) {
            _editorState.update { it.copy(hasUnsavedChanges = true, isBeforeComparisonActive = false) }
            rebuildMeshAsync()
        }
    }

    // --- Object Tap Placement, Selection & Procedural Forests ---

    fun onViewportTap(x: Float, y: Float) {
        val state = _editorState.value
        val ray = renderer.screenTouchToWorldRay(x, y) ?: return
        val snap = state.snapshot

        if (state.activeTab == EditorToolTab.NATURE && state.natureMode == NatureToolMode.SELECT_EDIT ||
            state.activeTab == EditorToolTab.BUILDING && state.buildingMode == BuildingToolMode.SELECT_EDIT ||
            state.activeTab == EditorToolTab.CAMERA
        ) {
            // Try picking an existing object
            val hit = CubeSphereTerrain.raycastPlanet(
                ray.first, ray.second, snap.generationConfig.planetSize,
                snap.resolution, activeHeights, null
            )
            if (hit != null) {
                val nearest = snap.objects.minByOrNull { obj ->
                    val dx = obj.nx - hit.nx; val dy = obj.ny - hit.ny; val dz = obj.nz - hit.nz
                    dx * dx + dy * dy + dz * dz
                }
                val distSq = nearest?.let {
                    val dx = it.nx - hit.nx; val dy = it.ny - hit.ny; val dz = it.nz - hit.nz
                    dx * dx + dy * dy + dz * dz
                } ?: Float.MAX_VALUE
                if (nearest != null && distSq < 0.025f) {
                    _editorState.update { it.copy(selectedObjectId = nearest.id) }
                    renderer.selectedObjectId = nearest.id
                    triggerHaptic()
                    return
                } else {
                    _editorState.update { it.copy(selectedObjectId = null) }
                    renderer.selectedObjectId = null
                }
            }
            return
        }

        val assetToPlace: AssetType? = when (state.activeTab) {
            EditorToolTab.NATURE -> if (state.natureMode == NatureToolMode.TAP_PLACE) state.selectedNatureAsset else null
            EditorToolTab.BUILDING -> if (state.buildingMode == BuildingToolMode.TAP_PLACE) state.selectedBuildingAsset else null
            else -> null
        }

        if (assetToPlace != null) {
            val hit = CubeSphereTerrain.raycastPlanet(
                ray.first, ray.second, snap.generationConfig.planetSize,
                snap.resolution, activeHeights,
                if (snap.waterConfig.enabled && assetToPlace != AssetType.BRIDGE_ARCH) snap.waterConfig.waterLevel else null
            ) ?: return

            var (nx, ny, nz) = Triple(hit.nx, hit.ny, hit.nz)
            if (state.gridSnapEnabled) {
                val snapped = snapDirectionToGrid(nx, ny, nz)
                nx = snapped[0]; ny = snapped[1]; nz = snapped[2]
            }

            pushUndoState()
            val newObj = PlacedObject(
                assetType = assetToPlace,
                nx = nx,
                ny = ny,
                nz = nz,
                yawDeg = if (assetToPlace.category == AssetCategory.NATURE) Random.nextFloat() * 360f else 0f,
                scale = assetToPlace.defaultScale
            )
            _editorState.update {
                it.copy(
                    snapshot = it.snapshot.copy(objects = it.snapshot.objects + newObj),
                    selectedObjectId = newObj.id,
                    hasUnsavedChanges = true
                )
            }
            triggerHaptic()
            pushRendererSceneOnly()
        }
    }

    private fun paintVegetationAt(nx: Float, ny: Float, nz: Float) {
        val state = _editorState.value
        val snap = state.snapshot
        if (activePaintCount > 120 || snap.objects.size >= 450) return

        val h = CubeSphereTerrain.sampleHeightAtDirection(snap.resolution, activeHeights, nx, ny, nz)
        if (snap.waterConfig.enabled && h < snap.waterConfig.waterLevel + 0.005f) return

        // Enforce spacing so brush doesn't stack 50 trees on the exact same pixel
        val minSpacingSq = (0.045f / (0.6f + state.vegetationPaintDensity * 0.1f)).let { it * it }
        val tooClose = snap.objects.any { obj ->
            val dx = obj.nx - nx; val dy = obj.ny - ny; val dz = obj.nz - nz
            dx * dx + dy * dy + dz * dz < minSpacingSq
        }
        if (tooClose) return

        if (!strokeUndoCaptured) {
            pushUndoState()
            strokeUndoCaptured = true
        }

        val spread = state.brushSettings.size * 0.6f
        val count = (state.vegetationPaintDensity / 3).coerceIn(1, 3)
        val added = mutableListOf<PlacedObject>()
        repeat(count) {
            val jx = nx + (Random.nextFloat() * 2f - 1f) * spread
            val jy = ny + (Random.nextFloat() * 2f - 1f) * spread
            val jz = nz + (Random.nextFloat() * 2f - 1f) * spread
            val len = sqrt(jx * jx + jy * jy + jz * jz).coerceAtLeast(1e-5f)
            val ux = jx / len; val uy = jy / len; val uz = jz / len
            val lh = CubeSphereTerrain.sampleHeightAtDirection(snap.resolution, activeHeights, ux, uy, uz)
            if (!snap.waterConfig.enabled || lh >= snap.waterConfig.waterLevel + 0.006f) {
                val variance = 1f + (Random.nextFloat() * 2f - 1f) * state.vegetationScaleVariance
                added.add(
                    PlacedObject(
                        assetType = state.selectedNatureAsset,
                        nx = ux, ny = uy, nz = uz,
                        yawDeg = Random.nextFloat() * 360f,
                        scale = (state.selectedNatureAsset.defaultScale * variance).coerceIn(0.45f, 2.2f)
                    )
                )
            }
        }
        if (added.isNotEmpty()) {
            activePaintCount += added.size
            _editorState.update {
                it.copy(
                    snapshot = it.snapshot.copy(objects = it.snapshot.objects + added),
                    hasUnsavedChanges = true
                )
            }
            pushRendererSceneOnly()
        }
    }

    fun generateProceduralForest(count: Int = 36) {
        val snap = _editorState.value.snapshot
        if (snap.objects.size >= 480) {
            _editorState.update { it.copy(errorBanner = "Object limit reached (480) for optimal mobile FPS.") }
            return
        }
        pushUndoState()
        val waterLvl = if (snap.waterConfig.enabled) snap.waterConfig.waterLevel else -1f
        val generated = mutableListOf<PlacedObject>()
        var attempts = 0
        val floraPool = when (snap.generationConfig.style) {
            PlanetStyle.DESERT -> listOf(AssetType.CACTUS, AssetType.BOULDER_ROCK, AssetType.PALM_TREE)
            PlanetStyle.ICE -> listOf(AssetType.SNOW_PINE, AssetType.BOULDER_ROCK)
            else -> listOf(AssetType.PINE_TREE, AssetType.OAK_TREE, AssetType.BUSH, AssetType.FOREST_CLUSTER)
        }
        while (generated.size < count && attempts < count * 12) {
            attempts++
            val z = Random.nextFloat() * 2f - 1f
            val theta = Random.nextFloat() * 2f * PI.toFloat()
            val rXY = sqrt((1f - z * z).coerceAtLeast(0f))
            val nx = rXY * cos(theta); val ny = z; val nz = rXY * sin(theta)
            val h = CubeSphereTerrain.sampleHeightAtDirection(snap.resolution, activeHeights, nx, ny, nz)
            if (h > waterLvl + 0.015f && h < 0.22f) {
                val type = if (kotlin.math.abs(ny) > 0.72f) AssetType.SNOW_PINE else floraPool.random()
                generated.add(
                    PlacedObject(
                        assetType = type,
                        nx = nx, ny = ny, nz = nz,
                        yawDeg = Random.nextFloat() * 360f,
                        scale = type.defaultScale * (0.78f + Random.nextFloat() * 0.48f)
                    )
                )
            }
        }
        _editorState.update {
            it.copy(
                snapshot = it.snapshot.copy(objects = it.snapshot.objects + generated),
                hasUnsavedChanges = true,
                statusBanner = "Planted ${generated.size} procedural flora objects"
            )
        }
        pushRendererSceneOnly()
    }

    // --- Object Manipulation (Rotate, Scale, Offset, Duplicate, Group, Delete) ---

    fun setNatureMode(mode: NatureToolMode) = _editorState.update { it.copy(natureMode = mode) }
    fun selectNatureAsset(type: AssetType) = _editorState.update { it.copy(selectedNatureAsset = type) }
    fun setVegetationPaintParams(density: Int, scaleVariance: Float) =
        _editorState.update { it.copy(vegetationPaintDensity = density, vegetationScaleVariance = scaleVariance) }

    fun setBuildingMode(mode: BuildingToolMode) = _editorState.update { it.copy(buildingMode = mode) }
    fun selectBuildingAsset(type: AssetType) = _editorState.update { it.copy(selectedBuildingAsset = type) }
    fun toggleGridSnap() = _editorState.update { it.copy(gridSnapEnabled = !it.gridSnapEnabled) }

    fun updateSelectedObject(transform: (PlacedObject) -> PlacedObject) {
        val selId = _editorState.value.selectedObjectId ?: return
        _editorState.update { state ->
            val updated = state.snapshot.objects.map { if (it.id == selId) transform(it) else it }
            state.copy(snapshot = state.snapshot.copy(objects = updated), hasUnsavedChanges = true)
        }
        pushRendererSceneOnly()
    }

    fun duplicateSelectedObject() {
        val state = _editorState.value
        val sel = state.snapshot.objects.firstOrNull { it.id == state.selectedObjectId } ?: return
        pushUndoState()
        val jx = sel.nx + 0.06f
        val jy = sel.ny + 0.02f
        val jz = sel.nz + 0.04f
        val len = sqrt(jx * jx + jy * jy + jz * jz)
        val copy = sel.copy(id = UUID.randomUUID().toString(), nx = jx / len, ny = jy / len, nz = jz / len)
        _editorState.update {
            it.copy(
                snapshot = it.snapshot.copy(objects = it.snapshot.objects + copy),
                selectedObjectId = copy.id,
                hasUnsavedChanges = true
            )
        }
        pushRendererSceneOnly()
    }

    fun groupNearbyCityObjects() {
        val state = _editorState.value
        val sel = state.snapshot.objects.firstOrNull { it.id == state.selectedObjectId } ?: return
        val newGroupId = "grp_${UUID.randomUUID().toString().take(6)}"
        var groupedCount = 0
        val updated = state.snapshot.objects.map { obj ->
            val dx = obj.nx - sel.nx; val dy = obj.ny - sel.ny; val dz = obj.nz - sel.nz
            if (dx * dx + dy * dy + dz * dz < 0.08f) {
                groupedCount++
                obj.copy(groupId = newGroupId)
            } else obj
        }
        _editorState.update {
            it.copy(
                snapshot = it.snapshot.copy(objects = updated),
                hasUnsavedChanges = true,
                statusBanner = "Grouped $groupedCount nearby structures"
            )
        }
    }

    fun deleteSelectedObject() {
        val state = _editorState.value
        val sel = state.snapshot.objects.firstOrNull { it.id == state.selectedObjectId } ?: return
        pushUndoState()
        val remaining = if (sel.groupId != null) {
            state.snapshot.objects.filterNot { it.groupId == sel.groupId }
        } else {
            state.snapshot.objects.filterNot { it.id == sel.id }
        }
        _editorState.update {
            it.copy(
                snapshot = it.snapshot.copy(objects = remaining),
                selectedObjectId = null,
                hasUnsavedChanges = true
            )
        }
        pushRendererSceneOnly()
    }

    // --- Water, Weather, Lighting, Materials ---

    fun updateWater(water: WaterConfig) {
        val levelChanged = water.waterLevel != _editorState.value.snapshot.waterConfig.waterLevel ||
            water.enabled != _editorState.value.snapshot.waterConfig.enabled
        _editorState.update {
            it.copy(snapshot = it.snapshot.copy(waterConfig = water), hasUnsavedChanges = true)
        }
        if (levelChanged) rebuildMeshAsync() else pushRendererSceneOnly()
    }

    fun updateWeather(weather: WeatherConfig) {
        _editorState.update {
            it.copy(snapshot = it.snapshot.copy(weatherConfig = weather), hasUnsavedChanges = true)
        }
        pushRendererSceneOnly()
    }

    fun updateLighting(lighting: LightingConfig, markDirty: Boolean = true) {
        _editorState.update {
            it.copy(
                snapshot = it.snapshot.copy(lightingConfig = lighting),
                hasUnsavedChanges = if (markDirty) true else it.hasUnsavedChanges
            )
        }
        pushRendererSceneOnly()
    }

    fun selectMaterialSlot(slot: MaterialSlot) {
        _editorState.update { it.copy(selectedMaterialSlot = slot) }
    }

    fun updateMaterial(updated: MaterialProperties) {
        _editorState.update { state ->
            val list = state.snapshot.materials.map { if (it.slot == updated.slot) updated else it }
            state.copy(snapshot = state.snapshot.copy(materials = list), hasUnsavedChanges = true)
        }
        rebuildMeshAsync()
    }

    fun resetMaterialsToStyle() {
        val style = _editorState.value.snapshot.generationConfig.style
        _editorState.update {
            it.copy(
                snapshot = it.snapshot.copy(materials = DefaultMaterials.forStyle(style)),
                hasUnsavedChanges = true,
                statusBanner = "Reset materials to ${style.displayName} defaults"
            )
        }
        rebuildMeshAsync()
    }

    // --- Undo / Redo ---

    private fun pushUndoState() {
        undoStack.addLast(activeHeights.copyOf() to _editorState.value.snapshot.objects)
        if (undoStack.size > 20) undoStack.removeFirst()
        redoStack.clear()
        _editorState.update { it.copy(canUndo = undoStack.isNotEmpty(), canRedo = false) }
    }

    fun undo() {
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(activeHeights.copyOf() to _editorState.value.snapshot.objects)
        activeHeights = prev.first
        _editorState.update {
            it.copy(
                snapshot = it.snapshot.copy(objects = prev.second),
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                hasUnsavedChanges = true
            )
        }
        rebuildMeshAsync()
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(activeHeights.copyOf() to _editorState.value.snapshot.objects)
        activeHeights = next.first
        _editorState.update {
            it.copy(
                snapshot = it.snapshot.copy(objects = next.second),
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                hasUnsavedChanges = true
            )
        }
        rebuildMeshAsync()
    }

    // --- Save, Rename, Duplicate, Delete, Import, Export ---

    fun saveCurrentWorld(customName: String? = null, onDone: (Boolean) -> Unit = {}) {
        val snap = _editorState.value.snapshot.let {
            if (!customName.isNullOrBlank()) it.copy(name = customName) else it
        }
        val heightsCopy = activeHeights.copyOf()
        val tris = latestMeshBuffers?.triangleCount ?: (6 * snap.resolution * snap.resolution * 2)

        renderer.enqueueCapture { bitmap ->
            viewModelScope.launch {
                try {
                    val thumb = bitmap?.let { Bitmap.createScaledBitmap(it, 320, 320, true) }
                    repository.saveProject(snap, heightsCopy, tris, thumbnail = thumb, isAutosave = false)
                    beforeComparisonHeights = heightsCopy.copyOf()
                    _editorState.update {
                        it.copy(
                            snapshot = snap,
                            hasUnsavedChanges = false,
                            statusBanner = "Saved '${snap.name}' locally"
                        )
                    }
                    refreshStorageOverview()
                    onDone(true)
                } catch (_: Throwable) {
                    _editorState.update { it.copy(errorBanner = "Save failed: check device storage") }
                    onDone(false)
                }
            }
        }
    }

    fun capturePreviewForExport() {
        renderer.enqueueCapture { bitmap ->
            _capturedExportPreview.value = bitmap
        }
    }

    fun exportImageToGallery(format: ImageExportFormat) {
        _isExporting.value = true
        _exportStatus.value = null
        renderer.enqueueCapture { bitmap ->
            viewModelScope.launch {
                if (bitmap == null) {
                    _exportStatus.value = "Capture failed: 3D viewport not ready."
                    _isExporting.value = false
                    return@launch
                }
                _capturedExportPreview.value = bitmap
                val res = repository.exportImageToGallery(bitmap, _editorState.value.snapshot.name, format)
                _exportStatus.value = res.fold(
                    onSuccess = { "Saved ${format.name} render to Pictures/MiniPlanet" },
                    onFailure = { "Export failed: ${it.localizedMessage}" }
                )
                _isExporting.value = false
            }
        }
    }

    fun exportGlbToUri(uri: Uri) {
        viewModelScope.launch {
            _isExporting.value = true
            _exportStatus.value = null
            try {
                val snap = _editorState.value.snapshot
                val mesh = latestMeshBuffers ?: withContext(Dispatchers.Default) {
                    ensureGeometryCache(snap.resolution, snap.generationConfig)
                    CubeSphereTerrain.buildMesh(
                        snap.resolution, cachedDirs, activeHeights, cachedSeamGroups,
                        snap.generationConfig, snap.waterConfig, snap.materials.associateBy { it.slot }
                    )
                }
                val out: OutputStream? = getApplication<Application>().contentResolver.openOutputStream(uri)
                if (out == null) {
                    _exportStatus.value = "Unable to open destination file."
                } else {
                    out.use { repository.exportGlbToStream(snap, activeHeights, mesh, it) }
                    _exportStatus.value = "Exported 3D GLB model successfully"
                }
            } catch (t: Throwable) {
                _exportStatus.value = "GLB export failed: ${t.localizedMessage}"
            } finally {
                _isExporting.value = false
            }
        }
    }

    fun exportBackupToUri(uri: Uri) {
        viewModelScope.launch {
            _isExporting.value = true
            _exportStatus.value = null
            try {
                val out = getApplication<Application>().contentResolver.openOutputStream(uri)
                if (out == null) {
                    _exportStatus.value = "Unable to open destination file."
                } else {
                    out.use { repository.exportZipBackup(_editorState.value.snapshot, activeHeights, it) }
                    _exportStatus.value = "Exported .miniplanet backup package"
                }
            } catch (t: Throwable) {
                _exportStatus.value = "Backup export failed: ${t.localizedMessage}"
            } finally {
                _isExporting.value = false
            }
        }
    }

    fun importBackupFromUri(uri: Uri, onImported: (String) -> Unit = {}) {
        viewModelScope.launch {
            try {
                val stream = getApplication<Application>().contentResolver.openInputStream(uri)
                if (stream == null) {
                    _exportStatus.value = "Cannot read selected file."
                    return@launch
                }
                val res = stream.use { repository.importZipBackup(it) }
                res.onSuccess { bundle ->
                    refreshStorageOverview()
                    _exportStatus.value = "Imported '${bundle.snapshot.name}'"
                    onImported(bundle.snapshot.id)
                }.onFailure { err ->
                    _exportStatus.value = err.message ?: "Import failed: corrupted backup."
                }
            } catch (t: Throwable) {
                _exportStatus.value = "Import failed: ${t.localizedMessage}"
            }
        }
    }

    fun renameSavedWorld(id: String, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch {
            repository.renameProject(id, newName.trim())
            if (_editorState.value.snapshot.id == id) {
                _editorState.update { it.copy(snapshot = it.snapshot.copy(name = newName.trim())) }
            }
        }
    }

    fun duplicateSavedWorld(id: String) {
        viewModelScope.launch {
            repository.duplicateProject(id)
            refreshStorageOverview()
        }
    }

    fun deleteSavedWorld(id: String) {
        viewModelScope.launch {
            repository.deleteProject(id)
            refreshStorageOverview()
        }
    }

    // --- Settings ---

    fun setRenderQuality(quality: RenderQuality) {
        viewModelScope.launch {
            settingsRepo.setRenderQuality(quality)
            // Resample active heightmap cleanly if resolution changed
            val currentSnap = _editorState.value.snapshot
            if (currentSnap.resolution != quality.faceResolution) {
                val newRes = quality.faceResolution
                val newDirs = CubeSphereTerrain.generateUnitSphereDirections(newRes, currentSnap.generationConfig.shape)
                val total = CubeSphereTerrain.vertexCountForResolution(newRes)
                val resampled = FloatArray(total) { i ->
                    CubeSphereTerrain.sampleHeightAtDirection(
                        currentSnap.resolution,
                        activeHeights,
                        newDirs[i * 3], newDirs[i * 3 + 1], newDirs[i * 3 + 2]
                    )
                }
                activeHeights = resampled
                beforeComparisonHeights = resampled.copyOf()
                _editorState.update {
                    it.copy(snapshot = it.snapshot.copy(resolution = newRes))
                }
                rebuildMeshAsync()
            }
        }
    }

    fun clearExportsCache() {
        viewModelScope.launch {
            val freed = repository.clearExportsCache()
            refreshStorageOverview()
            _exportStatus.value = "Cleared ${freed / 1024} KB of temporary exports"
        }
    }

    fun clearBanners() {
        _editorState.update { it.copy(statusBanner = null, errorBanner = null) }
        _exportStatus.value = null
    }

    private fun snapDirectionToGrid(nx: Float, ny: Float, nz: Float): FloatArray {
        val lat = kotlin.math.asin(ny.coerceIn(-1f, 1f))
        val lon = atan2(nz, nx)
        val step = (PI / 18.0).toFloat() // 10-degree grid on sphere
        val sLat = ((lat / step).roundToInt() * step).coerceIn(-1.48f, 1.48f)
        val sLon = (lon / step).roundToInt() * step
        val cLat = cos(sLat)
        return floatArrayOf(cLat * cos(sLon), sin(sLat), cLat * sin(sLon))
    }

    private fun triggerHaptic() {
        if (!preferences.value.hapticFeedback) return
        val ctx = getApplication<Application>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
        } else {
            @Suppress("DEPRECATION")
            val v = ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            @Suppress("DEPRECATION")
            v?.vibrate(14)
        }
    }
}
