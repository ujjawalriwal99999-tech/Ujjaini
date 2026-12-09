package com.example.engine.render

import android.graphics.Bitmap
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.domain.model.AssetType
import com.example.domain.model.LightingConfig
import com.example.domain.model.MaterialProperties
import com.example.domain.model.MaterialSlot
import com.example.domain.model.PlacedObject
import com.example.domain.model.PlanetGenerationConfig
import com.example.domain.model.PlanetShape
import com.example.domain.model.PlanetStyle
import com.example.domain.model.RenderQuality
import com.example.domain.model.WaterConfig
import com.example.domain.model.WeatherConfig
import com.example.domain.model.WeatherType
import com.example.engine.assets.LocalAssetMesh
import com.example.engine.assets.LocalAssetMeshGenerator
import com.example.engine.mesh.CubeSphereTerrain
import com.example.engine.mesh.PlanetMeshBuffers
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer
import java.util.concurrent.ConcurrentLinkedQueue
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

data class RenderTelemetry(
    val fps: Int = 60,
    val triangleCount: Int = 0,
    val objectCount: Int = 0,
    val glRenderer: String = "OpenGL ES 3.0"
)

class PlanetGlRenderer(
    private val onTelemetryUpdated: (RenderTelemetry) -> Unit,
    private val onLightingCycleTick: (Float) -> Unit
) : GLSurfaceView.Renderer {

    // Matrices
    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val invVpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    // Camera Orbit State (accessed on UI & GL threads via volatile/synchronized)
    @Volatile var cameraYawDeg = 35f
    @Volatile var cameraPitchDeg = 22f
    @Volatile var cameraDistance = 3.25f
    @Volatile var panX = 0f
    @Volatile var panY = 0f
    @Volatile var autoSpinPlanet = false

    // Brush Ring State
    @Volatile var brushActive = false
    @Volatile var brushDir = floatArrayOf(0f, 1f, 0f)
    @Volatile var brushRadiusRad = 0.2f
    @Volatile var brushColor = floatArrayOf(0.22f, 0.74f, 0.97f)

    // Selected object id
    @Volatile var selectedObjectId: String? = null

    // Scene state
    private val stateLock = Any()
    private var pendingTerrainMesh: PlanetMeshBuffers? = null
    private var pendingWaterResolution: Int = -1
    private var pendingWaterLevel: Float = 0.02f
    private var currentResolution: Int = 36
    private var currentHeights: FloatArray = FloatArray(0)
    private var currentConfig: PlanetGenerationConfig = PlanetGenerationConfig()
    private var currentWater: WaterConfig = WaterConfig()
    private var currentWeather: WeatherConfig = WeatherConfig()
    private var currentLighting: LightingConfig = LightingConfig()
    private var currentMaterials: Map<MaterialSlot, MaterialProperties> = emptyMap()
    private var currentObjects: List<PlacedObject> = emptyList()
    private var currentQuality: RenderQuality = RenderQuality.MEDIUM

    // GL Programs
    private var terrainProgram = 0
    private var waterProgram = 0
    private var atmoProgram = 0
    private var objectProgram = 0
    private var particleProgram = 0
    private var ringProgram = 0

    // Terrain VBO/IBO
    private var terrainVbo = 0
    private var terrainIbo = 0
    private var terrainIndexCount = 0
    private var terrainTriangleCount = 0

    // Water & Atmosphere Sphere VBO/IBO
    private var waterVbo = 0
    private var waterIbo = 0
    private var waterIndexCount = 0
    private var atmoVbo = 0
    private var atmoIbo = 0
    private var atmoIndexCount = 0

    // Planetary Ring VBO/IBO
    private var ringVbo = 0
    private var ringIbo = 0
    private var ringIndexCount = 0

    // Asset Mesh VBOs
    private val assetVbos = HashMap<AssetType, Pair<Int, Int>>() // vboId to vertexCount

    // Starfield, Clouds, Weather Particles
    private var starVbo = 0
    private var starCount = 420
    private var cloudVbo = 0
    private var cloudCount = 160
    private var weatherVbo = 0
    private var weatherCount = 0
    private val weatherSeeds = FloatArray(1000 * 4) // lat, lon, altOffset, phase

    // Viewport & Timing
    @Volatile var viewportWidth = 1080
    @Volatile var viewportHeight = 1920
    private var startTimeNs = System.nanoTime()
    private var lastFrameNs = System.nanoTime()
    private var frameCounter = 0
    private var fpsWindowStartNs = System.nanoTime()
    private var lightningFlash = 0f
    private var nextLightningTime = 3.5f

    private val captureQueue = ConcurrentLinkedQueue<(Bitmap?) -> Unit>()

    init {
        val rng = Random(777)
        for (i in 0 until 1000) {
            weatherSeeds[i * 4] = rng.nextFloat() * 2f - 1f // sin(lat)
            weatherSeeds[i * 4 + 1] = rng.nextFloat() * 2f * PI.toFloat() // lon
            weatherSeeds[i * 4 + 2] = rng.nextFloat() // alt phase
            weatherSeeds[i * 4 + 3] = 0.6f + rng.nextFloat() * 0.8f // speed factor
        }
    }

    fun updateScene(
        resolution: Int,
        heights: FloatArray,
        meshBuffers: PlanetMeshBuffers?,
        config: PlanetGenerationConfig,
        water: WaterConfig,
        weather: WeatherConfig,
        lighting: LightingConfig,
        materials: Map<MaterialSlot, MaterialProperties>,
        objects: List<PlacedObject>,
        quality: RenderQuality
    ) {
        synchronized(stateLock) {
            val resChanged = resolution != currentResolution
            val waterChanged = abs(water.waterLevel - currentWater.waterLevel) > 0.0005f || resChanged
            currentResolution = resolution
            currentHeights = heights
            currentConfig = config
            currentWater = water
            currentWeather = weather
            currentLighting = lighting
            currentMaterials = materials
            currentObjects = objects
            currentQuality = quality
            if (meshBuffers != null) {
                pendingTerrainMesh = meshBuffers
            }
            if (waterChanged || waterIndexCount == 0) {
                pendingWaterResolution = resolution
                pendingWaterLevel = water.waterLevel
            }
        }
    }

    fun enqueueCapture(callback: (Bitmap?) -> Unit) {
        captureQueue.add(callback)
    }

    fun screenTouchToWorldRay(touchX: Float, touchY: Float): Pair<FloatArray, FloatArray>? {
        val w = viewportWidth.coerceAtLeast(1)
        val h = viewportHeight.coerceAtLeast(1)
        val ndcX = (2f * touchX / w) - 1f
        val ndcY = 1f - (2f * touchY / h)

        val inv = FloatArray(16)
        synchronized(stateLock) {
            System.arraycopy(invVpMatrix, 0, inv, 0, 16)
        }
        val nearPt = floatArrayOf(ndcX, ndcY, -1f, 1f)
        val farPt = floatArrayOf(ndcX, ndcY, 1f, 1f)
        val nearWorld = FloatArray(4)
        val farWorld = FloatArray(4)
        Matrix.multiplyMV(nearWorld, 0, inv, 0, nearPt, 0)
        Matrix.multiplyMV(farWorld, 0, inv, 0, farPt, 0)
        if (abs(nearWorld[3]) < 1e-6f || abs(farWorld[3]) < 1e-6f) return null

        val ox = nearWorld[0] / nearWorld[3]
        val oy = nearWorld[1] / nearWorld[3]
        val oz = nearWorld[2] / nearWorld[3]
        val fx = farWorld[0] / farWorld[3]
        val fy = farWorld[1] / farWorld[3]
        val fz = farWorld[2] / farWorld[3]
        var dx = fx - ox
        var dy = fy - oy
        var dz = fz - oz
        val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-6f)
        dx /= len; dy /= len; dz /= len
        return floatArrayOf(ox, oy, oz) to floatArrayOf(dx, dy, dz)
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        terrainProgram = ShaderPrograms.compileProgram(ShaderPrograms.TERRAIN_VERT, ShaderPrograms.TERRAIN_FRAG)
        waterProgram = ShaderPrograms.compileProgram(ShaderPrograms.WATER_VERT, ShaderPrograms.WATER_FRAG)
        atmoProgram = ShaderPrograms.compileProgram(ShaderPrograms.ATMOSPHERE_VERT, ShaderPrograms.ATMOSPHERE_FRAG)
        objectProgram = ShaderPrograms.compileProgram(ShaderPrograms.OBJECT_VERT, ShaderPrograms.OBJECT_FRAG)
        particleProgram = ShaderPrograms.compileProgram(ShaderPrograms.PARTICLE_VERT, ShaderPrograms.PARTICLE_FRAG)
        ringProgram = ShaderPrograms.compileProgram(ShaderPrograms.RING_VERT, ShaderPrograms.RING_FRAG)

        val bufs = IntArray(8)
        GLES30.glGenBuffers(8, bufs, 0)
        terrainVbo = bufs[0]
        terrainIbo = bufs[1]
        waterVbo = bufs[2]
        waterIbo = bufs[3]
        atmoVbo = bufs[4]
        atmoIbo = bufs[5]
        ringVbo = bufs[6]
        ringIbo = bufs[7]

        val pBufs = IntArray(3)
        GLES30.glGenBuffers(3, pBufs, 0)
        starVbo = pBufs[0]
        cloudVbo = pBufs[1]
        weatherVbo = pBufs[2]

        uploadAtmosphereAndRing()
        uploadStarfield()
        uploadLocalAssetMeshes()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportWidth = width.coerceAtLeast(1)
        viewportHeight = height.coerceAtLeast(1)
        GLES30.glViewport(0, 0, viewportWidth, viewportHeight)
        val aspect = viewportWidth.toFloat() / viewportHeight.toFloat()
        Matrix.perspectiveM(projMatrix, 0, 44f, aspect, 0.1f, 60f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val nowNs = System.nanoTime()
        val dt = ((nowNs - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.1f)
        lastFrameNs = nowNs
        val elapsed = (nowNs - startTimeNs) / 1_000_000_000f

        val config: PlanetGenerationConfig
        val water: WaterConfig
        val weather: WeatherConfig
        val lighting: LightingConfig
        val materials: Map<MaterialSlot, MaterialProperties>
        val objects: List<PlacedObject>
        val heights: FloatArray
        val res: Int
        val quality: RenderQuality
        var meshToUpload: PlanetMeshBuffers?
        var waterResToUpload: Int
        var waterLevelToUpload: Float

        synchronized(stateLock) {
            config = currentConfig
            water = currentWater
            weather = currentWeather
            lighting = currentLighting
            materials = currentMaterials
            objects = currentObjects
            heights = currentHeights
            res = currentResolution
            quality = currentQuality
            meshToUpload = pendingTerrainMesh
            pendingTerrainMesh = null
            waterResToUpload = pendingWaterResolution
            pendingWaterResolution = -1
            waterLevelToUpload = pendingWaterLevel
        }

        if (meshToUpload != null) {
            uploadTerrainMesh(meshToUpload!!)
        }
        if (waterResToUpload > 0) {
            uploadWaterMesh(waterResToUpload, 1.0f + waterLevelToUpload)
        }

        if (autoSpinPlanet) {
            cameraYawDeg = (cameraYawDeg + dt * 14f) % 360f
        }
        if (lighting.autoCycle) {
            onLightingCycleTick(dt * lighting.cycleSpeed * 0.85f)
        }

        // Storm lightning flash simulation
        if (weather.weatherType == WeatherType.STORM && weather.stormLightning) {
            if (elapsed > nextLightningTime) {
                lightningFlash = 1.0f
                nextLightningTime = elapsed + 2.2f + Random.nextFloat() * 4.5f
            } else {
                lightningFlash = max(0f, lightningFlash - dt * 5.2f)
            }
        } else {
            lightningFlash = 0f
        }

        // Compute dynamic sun direction & color from time of day
        val sunAngleRad = ((lighting.timeOfDayHours - 6f) / 24f) * (2f * PI.toFloat())
        val azRad = Math.toRadians(lighting.sunAzimuthDeg.toDouble()).toFloat()
        val sunX = cos(sunAngleRad) * cos(azRad)
        val sunY = sin(sunAngleRad)
        val sunZ = cos(sunAngleRad) * sin(azRad)
        val sunDir = normalizeVec(floatArrayOf(sunX, sunY, sunZ))

        val dayFactor = ((sunY + 0.15f) / 0.65f).coerceIn(0f, 1f)
        val nightFactor = 1f - dayFactor
        val sunsetFactor = max(0f, 1f - abs(sunY) * 3.8f)

        val sunColor = floatArrayOf(
            1.0f,
            0.72f + 0.26f * dayFactor - 0.18f * sunsetFactor,
            0.55f + 0.40f * dayFactor - 0.30f * sunsetFactor
        )
        val skyBase = CubeSphereTerrain.parseHexRgb(lighting.skyColorHex)
        val atmoRgb = CubeSphereTerrain.parseHexRgb(lighting.atmosphereColorHex)
        val stormDarken = if (weather.weatherType == WeatherType.STORM) 1f - weather.intensity * 0.45f else 1f
        val bgR = (skyBase[0] * (0.32f + 0.68f * dayFactor) * stormDarken + lightningFlash * 0.28f).coerceIn(0f, 1f)
        val bgG = (skyBase[1] * (0.32f + 0.68f * dayFactor) * stormDarken + lightningFlash * 0.30f).coerceIn(0f, 1f)
        val bgB = (skyBase[2] * (0.36f + 0.64f * dayFactor) * stormDarken + lightningFlash * 0.38f).coerceIn(0f, 1f)

        GLES30.glClearColor(bgR, bgG, bgB, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        // Camera position from spherical orbit coordinates
        val pitchRad = Math.toRadians(cameraPitchDeg.coerceIn(-85f, 85f).toDouble()).toFloat()
        val yawRad = Math.toRadians(cameraYawDeg.toDouble()).toFloat()
        val camDist = cameraDistance.coerceIn(1.55f, 7.5f)
        val camX = camDist * cos(pitchRad) * sin(yawRad)
        val camY = camDist * sin(pitchRad)
        val camZ = camDist * cos(pitchRad) * cos(yawRad)

        Matrix.setLookAtM(
            viewMatrix, 0,
            camX + panX, camY + panY, camZ,
            panX, panY, 0f,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)
        synchronized(stateLock) {
            Matrix.invertM(invVpMatrix, 0, vpMatrix, 0)
        }

        // 1. Draw subtle starfield background
        drawStarfield(elapsed, dayFactor)

        // Planet model scale
        val pScale = config.planetSize.coerceIn(0.65f, 1.45f)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.scaleM(modelMatrix, 0, pScale, pScale, pScale)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

        val camPos = floatArrayOf(camX + panX, camY + panY, camZ)
        val ambientRgb = floatArrayOf(0.32f + atmoRgb[0] * 0.35f, 0.36f + atmoRgb[1] * 0.35f, 0.46f + atmoRgb[2] * 0.35f)
        val effectiveFog = max(weather.fogDensity, if (weather.weatherType == WeatherType.FOGGY) 0.35f + weather.intensity * 0.5f else 0f)

        // 2. Draw Terrain Mesh
        if (terrainIndexCount > 0) {
            drawTerrain(
                sunDir, sunColor, ambientRgb, camPos,
                floatArrayOf(bgR, bgG, bgB), atmoRgb,
                lighting, materials, effectiveFog
            )
        }

        // 3. Draw Placed 3D Nature & City Objects aligned to sphere normals
        if (objects.isNotEmpty() && heights.isNotEmpty()) {
            drawPlacedObjects(
                objects, heights, res, pScale,
                sunDir, sunColor, ambientRgb, lighting, nightFactor
            )
        }

        // 4. Draw Concentric Spherical Ocean / Lava Shell
        if (water.enabled && waterIndexCount > 0) {
            drawWaterSphere(
                water, config.style == PlanetStyle.VOLCANIC,
                sunDir, sunColor, camPos, atmoRgb, lighting, elapsed
            )
        }

        // 5. Draw Planetary Rings if RINGED shape
        if (config.shape == PlanetShape.RINGED && ringIndexCount > 0) {
            drawPlanetaryRings(pScale, atmoRgb)
        }

        // 6. Draw Atmosphere Fresnel Glow Shell
        if (lighting.atmosphereGlow > 0.02f && atmoIndexCount > 0) {
            drawAtmosphere(pScale, camPos, sunDir, atmoRgb, lighting.atmosphereGlow, dayFactor)
        }

        // 7. Draw 3D Clouds & Rain/Snow Particles
        drawCloudsAndWeather(weather, quality, pScale, elapsed, dayFactor, lightningFlash)

        // Process screenshot / export capture requests on GL thread
        while (true) {
            val cb = captureQueue.poll() ?: break
            cb(readFramebufferBitmap())
        }

        // Update FPS telemetry every 450ms
        frameCounter++
        val windowNs = nowNs - fpsWindowStartNs
        if (windowNs >= 450_000_000L) {
            val fps = ((frameCounter * 1_000_000_000.0) / windowNs).toInt().coerceIn(1, 120)
            frameCounter = 0
            fpsWindowStartNs = nowNs
            onTelemetryUpdated(
                RenderTelemetry(
                    fps = fps,
                    triangleCount = terrainTriangleCount,
                    objectCount = objects.size,
                    glRenderer = "OpenGL ES 3.0"
                )
            )
        }
    }

    private fun drawTerrain(
        sunDir: FloatArray,
        sunColor: FloatArray,
        ambientRgb: FloatArray,
        camPos: FloatArray,
        skyBg: FloatArray,
        atmoRgb: FloatArray,
        lighting: LightingConfig,
        materials: Map<MaterialSlot, MaterialProperties>,
        fogDensity: Float
    ) {
        GLES30.glUseProgram(terrainProgram)
        GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(terrainProgram, "uMvp"), 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(terrainProgram, "uModel"), 1, false, modelMatrix, 0)
        GLES30.glUniform3fv(GLES30.glGetUniformLocation(terrainProgram, "uSunDir"), 1, sunDir, 0)
        GLES30.glUniform3fv(GLES30.glGetUniformLocation(terrainProgram, "uSunColor"), 1, sunColor, 0)
        GLES30.glUniform3fv(GLES30.glGetUniformLocation(terrainProgram, "uAmbientColor"), 1, ambientRgb, 0)
        GLES30.glUniform3fv(GLES30.glGetUniformLocation(terrainProgram, "uCameraPos"), 1, camPos, 0)
        GLES30.glUniform3fv(GLES30.glGetUniformLocation(terrainProgram, "uSkyColor"), 1, skyBg, 0)
        GLES30.glUniform3fv(GLES30.glGetUniformLocation(terrainProgram, "uAtmosphereColor"), 1, atmoRgb, 0)

        GLES30.glUniform1f(GLES30.glGetUniformLocation(terrainProgram, "uSunIntensity"), lighting.directionalIntensity)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(terrainProgram, "uAmbientIntensity"), lighting.ambientIntensity)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(terrainProgram, "uFogDensity"), fogDensity)

        val grassMat = materials[MaterialSlot.GRASS]
        val rockMat = materials[MaterialSlot.ROCK]
        GLES30.glUniform1f(GLES30.glGetUniformLocation(terrainProgram, "uRoughness"), grassMat?.roughness ?: 0.72f)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(terrainProgram, "uMetallic"), rockMat?.metallic ?: 0.06f)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(terrainProgram, "uReflection"), grassMat?.reflection ?: 0.18f)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(terrainProgram, "uTexScale"), grassMat?.textureScale ?: 2.2f)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(terrainProgram, "uNormalDetail"), rockMat?.normalDetail ?: 0.65f)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(terrainProgram, "uShadowsEnabled"), if (lighting.shadowsEnabled) 1f else 0f)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(terrainProgram, "uLightningFlash"), lightningFlash)

        GLES30.glUniform1f(GLES30.glGetUniformLocation(terrainProgram, "uBrushActive"), if (brushActive) 1f else 0f)
        GLES30.glUniform3fv(GLES30.glGetUniformLocation(terrainProgram, "uBrushDir"), 1, brushDir, 0)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(terrainProgram, "uBrushRadiusRad"), brushRadiusRad)
        GLES30.glUniform3fv(GLES30.glGetUniformLocation(terrainProgram, "uBrushColor"), 1, brushColor, 0)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, terrainVbo)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, terrainIbo)
        val strideBytes = PlanetMeshBuffers.FLOATS_PER_VERTEX * 4
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, strideBytes, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, strideBytes, 12)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 3, GLES30.GL_FLOAT, false, strideBytes, 24)
        GLES30.glEnableVertexAttribArray(3)
        GLES30.glVertexAttribPointer(3, 1, GLES30.GL_FLOAT, false, strideBytes, 36)
        GLES30.glEnableVertexAttribArray(4)
        GLES30.glVertexAttribPointer(4, 1, GLES30.GL_FLOAT, false, strideBytes, 40)

        GLES30.glDrawElements(GLES30.GL_TRIANGLES, terrainIndexCount, GLES30.GL_UNSIGNED_INT, 0)

        for (loc in 0..4) GLES30.glDisableVertexAttribArray(loc)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0)
    }

    private fun drawWaterSphere(
        water: WaterConfig,
        isLava: Boolean,
        sunDir: FloatArray,
        sunColor: FloatArray,
        camPos: FloatArray,
        atmoRgb: FloatArray,
        lighting: LightingConfig,
        elapsed: Float
    ) {
        GLES30.glDepthMask(false)
        GLES30.glUseProgram(waterProgram)
        GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(waterProgram, "uMvp"), 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(waterProgram, "uModel"), 1, false, modelMatrix, 0)
        GLES30.glUniform3fv(GLES30.glGetUniformLocation(waterProgram, "uSunDir"), 1, sunDir, 0)
        GLES30.glUniform3fv(GLES30.glGetUniformLocation(waterProgram, "uSunColor"), 1, sunColor, 0)
        GLES30.glUniform3fv(GLES30.glGetUniformLocation(waterProgram, "uCameraPos"), 1, camPos, 0)
        GLES30.glUniform3fv(GLES30.glGetUniformLocation(waterProgram, "uShallowColor"), 1, CubeSphereTerrain.parseHexRgb(water.shallowColorHex), 0)
        GLES30.glUniform3fv(GLES30.glGetUniformLocation(waterProgram, "uDeepColor"), 1, CubeSphereTerrain.parseHexRgb(water.deepColorHex), 0)
        GLES30.glUniform3fv(GLES30.glGetUniformLocation(waterProgram, "uAtmosphereColor"), 1, atmoRgb, 0)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(waterProgram, "uSunIntensity"), lighting.directionalIntensity)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(waterProgram, "uAmbientIntensity"), lighting.ambientIntensity)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(waterProgram, "uTransparency"), water.transparency)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(waterProgram, "uReflection"), water.reflection)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(waterProgram, "uShorelineFoam"), water.shorelineFoam)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(waterProgram, "uTime"), elapsed)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(waterProgram, "uWaveHeight"), water.waveHeight)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(waterProgram, "uWaveSpeed"), water.waveSpeed)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(waterProgram, "uIsLava"), if (isLava) 1f else 0f)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, waterVbo)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, waterIbo)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 24, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, 24, 12)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, waterIndexCount, GLES30.GL_UNSIGNED_INT, 0)
        GLES30.glDisableVertexAttribArray(0)
        GLES30.glDisableVertexAttribArray(1)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0)
        GLES30.glDepthMask(true)
    }

    private fun drawPlacedObjects(
        objects: List<PlacedObject>,
        heights: FloatArray,
        res: Int,
        planetScale: Float,
        sunDir: FloatArray,
        sunColor: FloatArray,
        ambientRgb: FloatArray,
        lighting: LightingConfig,
        nightFactor: Float
    ) {
        GLES30.glUseProgram(objectProgram)
        GLES30.glUniform3fv(GLES30.glGetUniformLocation(objectProgram, "uSunDir"), 1, sunDir, 0)
        GLES30.glUniform3fv(GLES30.glGetUniformLocation(objectProgram, "uSunColor"), 1, sunColor, 0)
        GLES30.glUniform3fv(GLES30.glGetUniformLocation(objectProgram, "uAmbientColor"), 1, ambientRgb, 0)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(objectProgram, "uSunIntensity"), lighting.directionalIntensity)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(objectProgram, "uAmbientIntensity"), lighting.ambientIntensity)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(objectProgram, "uNightFactor"), nightFactor)

        val objModel = FloatArray(16)
        val objMvp = FloatArray(16)
        val rotMatrix = FloatArray(16)
        val scaleMatrix = FloatArray(16)
        val uMvpLoc = GLES30.glGetUniformLocation(objectProgram, "uMvp")
        val uModelLoc = GLES30.glGetUniformLocation(objectProgram, "uModel")
        val uSelLoc = GLES30.glGetUniformLocation(objectProgram, "uIsSelected")

        val stride = LocalAssetMesh.FLOATS_PER_VERTEX * 4

        for (obj in objects) {
            val (vbo, vCount) = assetVbos[obj.assetType] ?: continue
            val terrainH = CubeSphereTerrain.sampleHeightAtDirection(res, heights, obj.nx, obj.ny, obj.nz)
            val surfaceR = (1.0f + terrainH + obj.heightOffset) * planetScale

            // Build orthonormal basis aligned to sphere normal (up = (nx, ny, nz))
            val ux = obj.nx; val uy = obj.ny; val uz = obj.nz
            val refX = if (abs(uy) < 0.9f) 0f else 1f
            val refY = if (abs(uy) < 0.9f) 1f else 0f
            val refZ = 0f
            // right = normalize(cross(ref, up))
            var rx = refY * uz - refZ * uy
            var ry = refZ * ux - refX * uz
            var rz = refX * uy - refY * ux
            val rLen = sqrt(rx * rx + ry * ry + rz * rz).coerceAtLeast(1e-5f)
            rx /= rLen; ry /= rLen; rz /= rLen
            // forward = cross(up, right)
            val fx = uy * rz - uz * ry
            val fy = uz * rx - ux * rz
            val fz = ux * ry - uy * rx

            // Column-major matrix placing local +Y along sphere normal
            val basis = floatArrayOf(
                rx, ry, rz, 0f,
                ux, uy, uz, 0f,
                fx, fy, fz, 0f,
                ux * surfaceR, uy * surfaceR, uz * surfaceR, 1f
            )

            Matrix.setRotateM(rotMatrix, 0, obj.yawDeg, 0f, 1f, 0f)
            val s = obj.scale * planetScale
            Matrix.setIdentityM(scaleMatrix, 0)
            Matrix.scaleM(scaleMatrix, 0, s, s, s)

            val temp = FloatArray(16)
            Matrix.multiplyMM(temp, 0, rotMatrix, 0, scaleMatrix, 0)
            Matrix.multiplyMM(objModel, 0, basis, 0, temp, 0)
            Matrix.multiplyMM(objMvp, 0, vpMatrix, 0, objModel, 0)

            GLES30.glUniformMatrix4fv(uMvpLoc, 1, false, objMvp, 0)
            GLES30.glUniformMatrix4fv(uModelLoc, 1, false, objModel, 0)
            GLES30.glUniform1f(uSelLoc, if (obj.id == selectedObjectId) 1f else 0f)

            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
            GLES30.glEnableVertexAttribArray(0)
            GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
            GLES30.glEnableVertexAttribArray(1)
            GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 12)
            GLES30.glEnableVertexAttribArray(2)
            GLES30.glVertexAttribPointer(2, 3, GLES30.GL_FLOAT, false, stride, 24)
            GLES30.glEnableVertexAttribArray(3)
            GLES30.glVertexAttribPointer(3, 1, GLES30.GL_FLOAT, false, stride, 36)

            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, vCount)
        }
        for (loc in 0..3) GLES30.glDisableVertexAttribArray(loc)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    }

    private fun drawPlanetaryRings(planetScale: Float, atmoRgb: FloatArray) {
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glDepthMask(false)
        GLES30.glUseProgram(ringProgram)

        val ringModel = FloatArray(16)
        val ringMvp = FloatArray(16)
        Matrix.setIdentityM(ringModel, 0)
        Matrix.rotateM(ringModel, 0, 22f, 0f, 0f, 1f)
        Matrix.rotateM(ringModel, 0, 12f, 1f, 0f, 0f)
        Matrix.scaleM(ringModel, 0, planetScale, planetScale, planetScale)
        Matrix.multiplyMM(ringMvp, 0, vpMatrix, 0, ringModel, 0)

        GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(ringProgram, "uMvp"), 1, false, ringMvp, 0)
        GLES30.glUniform3fv(GLES30.glGetUniformLocation(ringProgram, "uRingColor"), 1, atmoRgb, 0)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, ringVbo)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ringIbo)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 24, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, 24, 12)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, ringIndexCount, GLES30.GL_UNSIGNED_INT, 0)
        GLES30.glDisableVertexAttribArray(0)
        GLES30.glDisableVertexAttribArray(1)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0)
        GLES30.glDepthMask(true)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
    }

    private fun drawAtmosphere(
        planetScale: Float,
        camPos: FloatArray,
        sunDir: FloatArray,
        atmoRgb: FloatArray,
        glowIntensity: Float,
        dayFactor: Float
    ) {
        GLES30.glDepthMask(false)
        GLES30.glUseProgram(atmoProgram)
        val atmoModel = FloatArray(16)
        val atmoMvp = FloatArray(16)
        Matrix.setIdentityM(atmoModel, 0)
        Matrix.scaleM(atmoModel, 0, planetScale * 1.24f, planetScale * 1.24f, planetScale * 1.24f)
        Matrix.multiplyMM(atmoMvp, 0, vpMatrix, 0, atmoModel, 0)

        GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(atmoProgram, "uMvp"), 1, false, atmoMvp, 0)
        GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(atmoProgram, "uModel"), 1, false, atmoModel, 0)
        GLES30.glUniform3fv(GLES30.glGetUniformLocation(atmoProgram, "uCameraPos"), 1, camPos, 0)
        GLES30.glUniform3fv(GLES30.glGetUniformLocation(atmoProgram, "uSunDir"), 1, sunDir, 0)
        GLES30.glUniform3fv(GLES30.glGetUniformLocation(atmoProgram, "uAtmosphereColor"), 1, atmoRgb, 0)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(atmoProgram, "uGlowIntensity"), glowIntensity)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(atmoProgram, "uTimeOfDayFactor"), dayFactor)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, atmoVbo)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, atmoIbo)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 24, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, 24, 12)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, atmoIndexCount, GLES30.GL_UNSIGNED_INT, 0)
        GLES30.glDisableVertexAttribArray(0)
        GLES30.glDisableVertexAttribArray(1)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0)
        GLES30.glDepthMask(true)
    }

    private fun drawStarfield(elapsed: Float, dayFactor: Float) {
        GLES30.glDepthMask(false)
        GLES30.glUseProgram(particleProgram)
        val starModel = FloatArray(16)
        val starMvp = FloatArray(16)
        Matrix.setRotateM(starModel, 0, elapsed * 0.4f, 0f, 1f, 0f)
        Matrix.multiplyMM(starMvp, 0, vpMatrix, 0, starModel, 0)
        GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(particleProgram, "uMvp"), 1, false, starMvp, 0)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(particleProgram, "uPointScale"), 42f)
        val starBright = 0.72f + (1f - dayFactor) * 0.28f
        GLES30.glUniform3f(GLES30.glGetUniformLocation(particleProgram, "uParticleColor"), starBright, starBright, 1.0f)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(particleProgram, "uSoftCircle"), 1f)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, starVbo)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 20, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 1, GLES30.GL_FLOAT, false, 20, 12)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 1, GLES30.GL_FLOAT, false, 20, 16)
        GLES30.glDrawArrays(GLES30.GL_POINTS, 0, starCount)
        for (loc in 0..2) GLES30.glDisableVertexAttribArray(loc)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glDepthMask(true)
    }

    private fun drawCloudsAndWeather(
        weather: WeatherConfig,
        quality: RenderQuality,
        planetScale: Float,
        elapsed: Float,
        dayFactor: Float,
        lightning: Float
    ) {
        val maxP = quality.maxParticles
        val windRad = Math.toRadians(weather.windDirectionDeg.toDouble()).toFloat()
        val windLonSpeed = cos(windRad) * (0.06f + weather.windSpeed * 0.35f)
        val windLatSpeed = sin(windRad) * (0.02f + weather.windSpeed * 0.14f)

        GLES30.glDepthMask(false)
        GLES30.glUseProgram(particleProgram)
        GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(particleProgram, "uMvp"), 1, false, vpMatrix, 0)

        // Cloud layer
        val activeClouds = ((weather.cloudDensity * min(220, maxP / 2))).toInt()
        if (activeClouds > 0) {
            val data = FloatArray(activeClouds * 5)
            val cloudAlt = 1.24f * planetScale
            for (i in 0 until activeClouds) {
                val sLat = (weatherSeeds[i * 4] + sin(elapsed * windLatSpeed + i) * 0.08f).coerceIn(-0.96f, 0.96f)
                val cLat = sqrt(max(0.01f, 1f - sLat * sLat))
                val lon = weatherSeeds[i * 4 + 1] + elapsed * windLonSpeed * weatherSeeds[i * 4 + 3]
                val r = cloudAlt + (weatherSeeds[i * 4 + 2] - 0.5f) * 0.04f
                data[i * 5] = r * cLat * cos(lon)
                data[i * 5 + 1] = r * sLat
                data[i * 5 + 2] = r * cLat * sin(lon)
                data[i * 5 + 3] = 2.4f + weatherSeeds[i * 4 + 2] * 2.2f
                data[i * 5 + 4] = (0.32f + weather.cloudDensity * 0.35f).coerceIn(0.1f, 0.72f)
            }
            uploadDynamicBuffer(cloudVbo, data)
            val stormTint = if (weather.weatherType == WeatherType.STORM) 0.48f else 1.0f
            val cBright = ((0.45f + 0.52f * dayFactor) * stormTint + lightning * 0.45f).coerceIn(0f, 1f)
            GLES30.glUniform1f(GLES30.glGetUniformLocation(particleProgram, "uPointScale"), 46f)
            GLES30.glUniform3f(GLES30.glGetUniformLocation(particleProgram, "uParticleColor"), cBright, cBright, min(1f, cBright + 0.06f))
            GLES30.glUniform1f(GLES30.glGetUniformLocation(particleProgram, "uSoftCircle"), 1f)

            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, cloudVbo)
            GLES30.glEnableVertexAttribArray(0)
            GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 20, 0)
            GLES30.glEnableVertexAttribArray(1)
            GLES30.glVertexAttribPointer(1, 1, GLES30.GL_FLOAT, false, 20, 12)
            GLES30.glEnableVertexAttribArray(2)
            GLES30.glVertexAttribPointer(2, 1, GLES30.GL_FLOAT, false, 20, 16)
            GLES30.glDrawArrays(GLES30.GL_POINTS, 0, activeClouds)
        }

        // Rain / Snow / Storm precipitation particles falling inward toward planet surface
        if (weather.weatherType == WeatherType.RAIN || weather.weatherType == WeatherType.SNOW || weather.weatherType == WeatherType.STORM) {
            val activePrecip = (weather.intensity * maxP).toInt().coerceIn(30, maxP)
            val isSnow = weather.weatherType == WeatherType.SNOW
            val fallSpeed = if (isSnow) 0.25f else 0.95f
            val data = FloatArray(activePrecip * 5)
            for (i in 0 until activePrecip) {
                val baseIdx = (i + 200) % 1000
                val fallPhase = (weatherSeeds[baseIdx * 4 + 2] + elapsed * fallSpeed * weatherSeeds[baseIdx * 4 + 3]) % 1f
                val r = (1.32f - fallPhase * 0.28f) * planetScale
                val sLat = (weatherSeeds[baseIdx * 4] + sin(elapsed * 1.4f + i) * (if (isSnow) 0.06f else 0.01f)).coerceIn(-0.98f, 0.98f)
                val cLat = sqrt(max(0.01f, 1f - sLat * sLat))
                val lon = weatherSeeds[baseIdx * 4 + 1] + elapsed * windLonSpeed * 1.4f
                data[i * 5] = r * cLat * cos(lon)
                data[i * 5 + 1] = r * sLat
                data[i * 5 + 2] = r * cLat * sin(lon)
                data[i * 5 + 3] = if (isSnow) 0.95f else 0.65f
                data[i * 5 + 4] = (1f - fallPhase) * (0.55f + weather.intensity * 0.4f)
            }
            uploadDynamicBuffer(weatherVbo, data)
            GLES30.glUniform1f(GLES30.glGetUniformLocation(particleProgram, "uPointScale"), 36f)
            if (isSnow) {
                GLES30.glUniform3f(GLES30.glGetUniformLocation(particleProgram, "uParticleColor"), 0.94f, 0.98f, 1.0f)
                GLES30.glUniform1f(GLES30.glGetUniformLocation(particleProgram, "uSoftCircle"), 1f)
            } else {
                GLES30.glUniform3f(GLES30.glGetUniformLocation(particleProgram, "uParticleColor"), 0.56f, 0.84f, 1.0f)
                GLES30.glUniform1f(GLES30.glGetUniformLocation(particleProgram, "uSoftCircle"), 0f)
            }

            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, weatherVbo)
            GLES30.glEnableVertexAttribArray(0)
            GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 20, 0)
            GLES30.glEnableVertexAttribArray(1)
            GLES30.glVertexAttribPointer(1, 1, GLES30.GL_FLOAT, false, 20, 12)
            GLES30.glEnableVertexAttribArray(2)
            GLES30.glVertexAttribPointer(2, 1, GLES30.GL_FLOAT, false, 20, 16)
            GLES30.glDrawArrays(GLES30.GL_POINTS, 0, activePrecip)
        }

        for (loc in 0..2) GLES30.glDisableVertexAttribArray(loc)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glDepthMask(true)
    }

    private fun uploadTerrainMesh(mesh: PlanetMeshBuffers) {
        val vBuf = toFloatBuffer(mesh.vertexData)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, terrainVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, mesh.vertexData.size * 4, vBuf, GLES30.GL_DYNAMIC_DRAW)

        val iBuf = toIntBuffer(mesh.indices)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, terrainIbo)
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, mesh.indices.size * 4, iBuf, GLES30.GL_STATIC_DRAW)

        terrainIndexCount = mesh.indices.size
        terrainTriangleCount = mesh.triangleCount
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0)
    }

    private fun uploadWaterMesh(res: Int, waterRadius: Float) {
        val (verts, indices) = CubeSphereTerrain.buildWaterSphereMesh(min(res, 36), waterRadius)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, waterVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, verts.size * 4, toFloatBuffer(verts), GLES30.GL_STATIC_DRAW)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, waterIbo)
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, indices.size * 4, toIntBuffer(indices), GLES30.GL_STATIC_DRAW)
        waterIndexCount = indices.size
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0)
    }

    private fun uploadAtmosphereAndRing() {
        val (atmoVerts, atmoIndices) = CubeSphereTerrain.buildWaterSphereMesh(20, 1.0f)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, atmoVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, atmoVerts.size * 4, toFloatBuffer(atmoVerts), GLES30.GL_STATIC_DRAW)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, atmoIbo)
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, atmoIndices.size * 4, toIntBuffer(atmoIndices), GLES30.GL_STATIC_DRAW)
        atmoIndexCount = atmoIndices.size

        val (ringVerts, ringIndices) = CubeSphereTerrain.buildPlanetaryRingMesh()
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, ringVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, ringVerts.size * 4, toFloatBuffer(ringVerts), GLES30.GL_STATIC_DRAW)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ringIbo)
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, ringIndices.size * 4, toIntBuffer(ringIndices), GLES30.GL_STATIC_DRAW)
        ringIndexCount = ringIndices.size

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0)
    }

    private fun uploadStarfield() {
        val rng = Random(999)
        val stars = FloatArray(starCount * 5)
        for (i in 0 until starCount) {
            val z = rng.nextFloat() * 2f - 1f
            val theta = rng.nextFloat() * 2f * PI.toFloat()
            val rXY = sqrt(max(0f, 1f - z * z))
            val dist = 16f + rng.nextFloat() * 14f
            stars[i * 5] = dist * rXY * cos(theta)
            stars[i * 5 + 1] = dist * z
            stars[i * 5 + 2] = dist * rXY * sin(theta)
            stars[i * 5 + 3] = 0.6f + rng.nextFloat() * 1.4f
            stars[i * 5 + 4] = 0.25f + rng.nextFloat() * 0.70f
        }
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, starVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, stars.size * 4, toFloatBuffer(stars), GLES30.GL_STATIC_DRAW)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    }

    private fun uploadLocalAssetMeshes() {
        val types = AssetType.entries
        val ids = IntArray(types.size)
        GLES30.glGenBuffers(types.size, ids, 0)
        types.forEachIndexed { idx, type ->
            val mesh = LocalAssetMeshGenerator.getMesh(type)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, ids[idx])
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, mesh.vertexData.size * 4, toFloatBuffer(mesh.vertexData), GLES30.GL_STATIC_DRAW)
            assetVbos[type] = ids[idx] to mesh.vertexCount
        }
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    }

    private fun uploadDynamicBuffer(vbo: Int, data: FloatArray) {
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, data.size * 4, toFloatBuffer(data), GLES30.GL_STREAM_DRAW)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    }

    private fun readFramebufferBitmap(): Bitmap? {
        return try {
            val w = viewportWidth
            val h = viewportHeight
            val buf = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
            GLES30.glReadPixels(0, 0, w, h, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buf)
            val pixels = IntArray(w * h)
            buf.rewind()
            val intBuf = buf.asIntBuffer()
            intBuf.get(pixels)
            // Flip vertically & convert ABGR -> ARGB
            val flipped = IntArray(w * h)
            for (y in 0 until h) {
                val srcRow = y * w
                val dstRow = (h - 1 - y) * w
                for (x in 0 until w) {
                    val abgr = pixels[srcRow + x]
                    val r = abgr and 0xFF
                    val g = (abgr shr 8) and 0xFF
                    val b = (abgr shr 16) and 0xFF
                    val a = 0xFF
                    flipped[dstRow + x] = (a shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
            Bitmap.createBitmap(flipped, w, h, Bitmap.Config.ARGB_8888)
        } catch (_: Throwable) {
            null
        }
    }

    private fun toFloatBuffer(arr: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(arr.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(arr)
            position(0)
        }

    private fun toIntBuffer(arr: IntArray): IntBuffer =
        ByteBuffer.allocateDirect(arr.size * 4).order(ByteOrder.nativeOrder()).asIntBuffer().apply {
            put(arr)
            position(0)
        }

    private fun normalizeVec(v: FloatArray): FloatArray {
        val len = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]).coerceAtLeast(1e-6f)
        return floatArrayOf(v[0] / len, v[1] / len, v[2] / len)
    }
}
