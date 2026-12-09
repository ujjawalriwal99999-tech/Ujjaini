package com.example.domain.model

import com.squareup.moshi.JsonClass
import java.util.UUID

enum class PlanetStyle(
    val displayName: String,
    val subtitle: String,
    val defaultSkyHex: String,
    val defaultAtmosphereHex: String,
    val defaultWaterShallowHex: String,
    val defaultWaterDeepHex: String,
    val defaultWaterLevel: Float
) {
    EARTH_LIKE(
        displayName = "Earth-like",
        subtitle = "Lush continents, azure seas & snowy peaks",
        defaultSkyHex = "#0B192C",
        defaultAtmosphereHex = "#38BDF8",
        defaultWaterShallowHex = "#22D3EE",
        defaultWaterDeepHex = "#0369A1",
        defaultWaterLevel = 0.02f
    ),
    DESERT(
        displayName = "Desert World",
        subtitle = "Sun-baked dunes, mesas & rare oases",
        defaultSkyHex = "#26140D",
        defaultAtmosphereHex = "#F59E0B",
        defaultWaterShallowHex = "#2DD4BF",
        defaultWaterDeepHex = "#0F766E",
        defaultWaterLevel = -0.14f
    ),
    ICE(
        displayName = "Glacial Ice",
        subtitle = "Frozen ridges, crystal plains & polar seas",
        defaultSkyHex = "#0A1B2E",
        defaultAtmosphereHex = "#A5F3FC",
        defaultWaterShallowHex = "#67E8F9",
        defaultWaterDeepHex = "#164E63",
        defaultWaterLevel = 0.0f
    ),
    OCEAN(
        displayName = "Oceanic",
        subtitle = "Vast deep oceans & volcanic island chains",
        defaultSkyHex = "#071526",
        defaultAtmosphereHex = "#06B6D4",
        defaultWaterShallowHex = "#34D399",
        defaultWaterDeepHex = "#0C4A6E",
        defaultWaterLevel = 0.11f
    ),
    VOLCANIC(
        displayName = "Volcanic",
        subtitle = "Basalt spires, ash plains & glowing magma",
        defaultSkyHex = "#1C0B0B",
        defaultAtmosphereHex = "#FB7185",
        defaultWaterShallowHex = "#F97316",
        defaultWaterDeepHex = "#991B1B",
        defaultWaterLevel = -0.02f
    ),
    FANTASY(
        displayName = "Nebula Fantasy",
        subtitle = "Bioluminescent flora, amethyst peaks & mystic seas",
        defaultSkyHex = "#170C2E",
        defaultAtmosphereHex = "#C084FC",
        defaultWaterShallowHex = "#5EEAD4",
        defaultWaterDeepHex = "#4C1D95",
        defaultWaterLevel = 0.03f
    )
}

enum class PlanetShape(val displayName: String) {
    SPHERE("Classic Sphere"),
    OBLATE("Oblate Spheroid"),
    ASTEROID("Chunky Asteroid"),
    FLOATING_PLATEAUS("Terraced Plateaus"),
    RINGED("Ringed Planet")
}

enum class SurfaceType(val displayName: String) {
    CONTINENTAL("Continental"),
    ARCHIPELAGO("Archipelago"),
    CANYONS("Canyons & Mesas"),
    CRATERED("Cratered"),
    HIGHLANDS("Alpine Highlands")
}

enum class RenderQuality(val displayName: String, val faceResolution: Int, val maxParticles: Int) {
    LOW("Low (Battery Saver)", 24, 220),
    MEDIUM("Medium (Balanced)", 36, 480),
    HIGH("High (Studio)", 50, 900)
}

@JsonClass(generateAdapter = true)
data class PlanetGenerationConfig(
    val planetSize: Float = 1.0f, // 0.7f .. 1.4f visual scale
    val shape: PlanetShape = PlanetShape.SPHERE,
    val surfaceType: SurfaceType = SurfaceType.CONTINENTAL,
    val terrainDensity: Float = 0.55f, // noise frequency 0.2 .. 1.0
    val seed: Long = 42081L,
    val terrainHeight: Float = 0.24f, // displacement amplitude 0.05 .. 0.45
    val mountainDistribution: Float = 0.55f, // 0.0 .. 1.0
    val islandGeneration: Float = 0.40f, // 0.0 .. 1.0
    val landOceanRatio: Float = 0.52f, // 0.15 .. 0.85
    val style: PlanetStyle = PlanetStyle.EARTH_LIKE
)

enum class TerrainBrushType(val displayName: String) {
    RAISE("Raise"),
    LOWER("Lower"),
    SMOOTH("Smooth"),
    FLATTEN("Flatten"),
    MOUNTAIN("Mountain"),
    VALLEY("Valley"),
    ISLAND("Island"),
    EROSION("Erosion"),
    RIVER_CARVE("River")
}

enum class BrushFalloff(val displayName: String) {
    SMOOTH("Smooth"),
    LINEAR("Linear"),
    SHARP("Sharp")
}

data class TerrainBrushSettings(
    val brushType: TerrainBrushType = TerrainBrushType.RAISE,
    val size: Float = 0.22f, // angular radius in radians (0.05..0.55)
    val strength: Float = 0.50f, // 0.05..1.0
    val falloff: BrushFalloff = BrushFalloff.SMOOTH
)

@JsonClass(generateAdapter = true)
data class WaterConfig(
    val enabled: Boolean = true,
    val waterLevel: Float = 0.02f, // -0.25 .. 0.25 relative to base sphere radius
    val shallowColorHex: String = "#22D3EE",
    val deepColorHex: String = "#0369A1",
    val transparency: Float = 0.78f,
    val waveHeight: Float = 0.45f,
    val waveSpeed: Float = 1.0f,
    val shorelineFoam: Float = 0.75f,
    val reflection: Float = 0.70f,
    val hasRiversAndLakes: Boolean = true
)

enum class WeatherType(val displayName: String) {
    CLEAR("Clear"),
    RAIN("Rain"),
    SNOW("Snow"),
    STORM("Storm"),
    FOGGY("Misty Fog")
}

@JsonClass(generateAdapter = true)
data class WeatherConfig(
    val weatherType: WeatherType = WeatherType.CLEAR,
    val intensity: Float = 0.5f,
    val windDirectionDeg: Float = 45f,
    val windSpeed: Float = 0.45f,
    val cloudDensity: Float = 0.42f,
    val fogDensity: Float = 0.18f,
    val stormLightning: Boolean = true
)

@JsonClass(generateAdapter = true)
data class LightingConfig(
    val timeOfDayHours: Float = 10.5f, // 0..24
    val autoCycle: Boolean = false,
    val cycleSpeed: Float = 1.0f,
    val sunAzimuthDeg: Float = 35f,
    val sunElevationDeg: Float = 42f,
    val directionalIntensity: Float = 1.15f,
    val ambientIntensity: Float = 0.34f,
    val skyColorHex: String = "#0B192C",
    val atmosphereColorHex: String = "#38BDF8",
    val atmosphereGlow: Float = 0.72f,
    val shadowsEnabled: Boolean = true
)

enum class MaterialSlot(val displayName: String) {
    GRASS("Grass"),
    SAND("Sand"),
    ROCK("Rock"),
    SNOW("Snow"),
    ICE("Ice"),
    WATER("Water"),
    LAVA("Lava"),
    SOIL("Soil")
}

@JsonClass(generateAdapter = true)
data class MaterialProperties(
    val slot: MaterialSlot,
    val colorHex: String,
    val roughness: Float = 0.65f,
    val metallic: Float = 0.05f,
    val reflection: Float = 0.25f,
    val textureScale: Float = 2.0f,
    val normalDetail: Float = 0.55f
)

enum class AssetCategory(val displayName: String) {
    NATURE("Nature & Flora"),
    BUILDING("Buildings & Cities")
}

enum class AssetType(
    val displayName: String,
    val category: AssetCategory,
    val defaultScale: Float,
    val description: String
) {
    PINE_TREE("Pine Tree", AssetCategory.NATURE, 1.0f, "Conical alpine evergreen"),
    OAK_TREE("Oak Tree", AssetCategory.NATURE, 1.0f, "Broad canopy deciduous tree"),
    PALM_TREE("Palm Tree", AssetCategory.NATURE, 1.05f, "Curved coastal tropical palm"),
    GRASS_TUFT("Grass Tuft", AssetCategory.NATURE, 0.85f, "Lush meadow grass cluster"),
    FLOWER_PATCH("Flowers", AssetCategory.NATURE, 0.85f, "Colorful wildflower blooms"),
    BOULDER_ROCK("Boulder", AssetCategory.NATURE, 1.0f, "Faceted granite boulder"),
    BUSH("Shrub Bush", AssetCategory.NATURE, 0.9f, "Dense rounded foliage shrub"),
    FOREST_CLUSTER("Forest Grove", AssetCategory.NATURE, 1.35f, "Multi-tree woodland cluster"),
    CACTUS("Desert Cactus", AssetCategory.NATURE, 1.0f, "Saguaro desert succulent"),
    SNOW_PINE("Frost Pine", AssetCategory.NATURE, 1.05f, "Snow-dusted winter evergreen"),
    HOUSE("Cozy House", AssetCategory.BUILDING, 1.0f, "Pitched-roof cottage with warm windows"),
    MODERN_BUILDING("Skyscraper", AssetCategory.BUILDING, 1.15f, "Sleek multi-story tower block"),
    ROAD_SEGMENT("Road Tile", AssetCategory.BUILDING, 1.0f, "Asphalt roadway segment with lane stripe"),
    BRIDGE_ARCH("Arch Bridge", AssetCategory.BUILDING, 1.1f, "Curved stone & steel bridge span"),
    TOWER("Watchtower", AssetCategory.BUILDING, 1.05f, "Tall spire lookout tower"),
    CITY_BLOCK("City District", AssetCategory.BUILDING, 1.35f, "Clustered miniature urban block"),
    VILLAGE_HUT("Village Hut", AssetCategory.BUILDING, 0.95f, "Round timber & thatch dwelling"),
    CUSTOM_MONUMENT("Crystal Spire", AssetCategory.BUILDING, 1.1f, "Luminous geometric monument")
}

@JsonClass(generateAdapter = true)
data class PlacedObject(
    val id: String = UUID.randomUUID().toString(),
    val assetType: AssetType,
    val nx: Float,
    val ny: Float,
    val nz: Float,
    val yawDeg: Float = 0f,
    val scale: Float = 1.0f,
    val heightOffset: Float = 0f,
    val groupId: String? = null
)

enum class EditorToolTab(val label: String) {
    CAMERA("Orbit"),
    TERRAIN("Terrain"),
    WATER("Water"),
    NATURE("Nature"),
    BUILDING("City"),
    WEATHER("Weather"),
    LIGHTING("Light"),
    MATERIALS("Surface")
}

enum class CameraPreset(val displayName: String, val yawDeg: Float, val pitchDeg: Float, val distance: Float) {
    DEFAULT("Hero 3/4", 35f, 22f, 3.25f),
    NORTH_POLE("North Pole", 0f, 82f, 3.2f),
    EQUATOR("Equator", 90f, 0f, 3.1f),
    HORIZON("Horizon", 18f, 8f, 2.35f),
    LOW_ORBIT("Close Surface", 45f, 32f, 2.05f)
}

@JsonClass(generateAdapter = true)
data class PlanetWorldSnapshot(
    val id: String,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
    val resolution: Int,
    val generationConfig: PlanetGenerationConfig,
    val waterConfig: WaterConfig,
    val weatherConfig: WeatherConfig,
    val lightingConfig: LightingConfig,
    val materials: List<MaterialProperties>,
    val objects: List<PlacedObject>
)

object DefaultMaterials {
    fun forStyle(style: PlanetStyle): List<MaterialProperties> = when (style) {
        PlanetStyle.EARTH_LIKE -> listOf(
            MaterialProperties(MaterialSlot.GRASS, "#3B9E4B", roughness = 0.78f, metallic = 0.0f, reflection = 0.12f, textureScale = 2.4f, normalDetail = 0.55f),
            MaterialProperties(MaterialSlot.SAND, "#E3C888", roughness = 0.85f, metallic = 0.0f, reflection = 0.10f, textureScale = 3.0f, normalDetail = 0.45f),
            MaterialProperties(MaterialSlot.ROCK, "#6D7682", roughness = 0.80f, metallic = 0.08f, reflection = 0.18f, textureScale = 2.2f, normalDetail = 0.80f),
            MaterialProperties(MaterialSlot.SNOW, "#F1F5F9", roughness = 0.55f, metallic = 0.02f, reflection = 0.35f, textureScale = 1.8f, normalDetail = 0.35f),
            MaterialProperties(MaterialSlot.ICE, "#A5F3FC", roughness = 0.20f, metallic = 0.10f, reflection = 0.75f, textureScale = 1.5f, normalDetail = 0.40f),
            MaterialProperties(MaterialSlot.WATER, "#0284C7", roughness = 0.12f, metallic = 0.15f, reflection = 0.85f, textureScale = 2.5f, normalDetail = 0.65f),
            MaterialProperties(MaterialSlot.LAVA, "#F97316", roughness = 0.45f, metallic = 0.05f, reflection = 0.30f, textureScale = 2.0f, normalDetail = 0.70f),
            MaterialProperties(MaterialSlot.SOIL, "#7C583B", roughness = 0.90f, metallic = 0.0f, reflection = 0.08f, textureScale = 2.6f, normalDetail = 0.65f)
        )
        PlanetStyle.DESERT -> listOf(
            MaterialProperties(MaterialSlot.GRASS, "#9AA65A", roughness = 0.85f, textureScale = 2.4f),
            MaterialProperties(MaterialSlot.SAND, "#E8A85C", roughness = 0.88f, textureScale = 3.2f),
            MaterialProperties(MaterialSlot.ROCK, "#A65E3E", roughness = 0.78f, textureScale = 2.1f, normalDetail = 0.85f),
            MaterialProperties(MaterialSlot.SNOW, "#FDE68A", roughness = 0.70f),
            MaterialProperties(MaterialSlot.ICE, "#BAE6FD", roughness = 0.25f, reflection = 0.65f),
            MaterialProperties(MaterialSlot.WATER, "#0D9488", roughness = 0.15f, reflection = 0.80f),
            MaterialProperties(MaterialSlot.LAVA, "#EF4444", roughness = 0.40f),
            MaterialProperties(MaterialSlot.SOIL, "#B4693E", roughness = 0.90f)
        )
        PlanetStyle.ICE -> listOf(
            MaterialProperties(MaterialSlot.GRASS, "#7DD3FC", roughness = 0.55f, reflection = 0.35f),
            MaterialProperties(MaterialSlot.SAND, "#CBD5E1", roughness = 0.65f),
            MaterialProperties(MaterialSlot.ROCK, "#475569", roughness = 0.75f, normalDetail = 0.80f),
            MaterialProperties(MaterialSlot.SNOW, "#F8FAFC", roughness = 0.48f, reflection = 0.45f),
            MaterialProperties(MaterialSlot.ICE, "#67E8F9", roughness = 0.14f, metallic = 0.12f, reflection = 0.88f),
            MaterialProperties(MaterialSlot.WATER, "#0E7490", roughness = 0.12f, reflection = 0.85f),
            MaterialProperties(MaterialSlot.LAVA, "#38BDF8", roughness = 0.35f),
            MaterialProperties(MaterialSlot.SOIL, "#64748B", roughness = 0.80f)
        )
        PlanetStyle.OCEAN -> listOf(
            MaterialProperties(MaterialSlot.GRASS, "#22C55E", roughness = 0.74f),
            MaterialProperties(MaterialSlot.SAND, "#FDE08D", roughness = 0.82f),
            MaterialProperties(MaterialSlot.ROCK, "#525D6B", roughness = 0.78f, normalDetail = 0.75f),
            MaterialProperties(MaterialSlot.SNOW, "#F1F5F9", roughness = 0.55f),
            MaterialProperties(MaterialSlot.ICE, "#99F6E4", roughness = 0.18f, reflection = 0.75f),
            MaterialProperties(MaterialSlot.WATER, "#0284C7", roughness = 0.10f, reflection = 0.90f),
            MaterialProperties(MaterialSlot.LAVA, "#F97316", roughness = 0.45f),
            MaterialProperties(MaterialSlot.SOIL, "#6B4F3B", roughness = 0.88f)
        )
        PlanetStyle.VOLCANIC -> listOf(
            MaterialProperties(MaterialSlot.GRASS, "#57534E", roughness = 0.88f),
            MaterialProperties(MaterialSlot.SAND, "#44403C", roughness = 0.90f),
            MaterialProperties(MaterialSlot.ROCK, "#292524", roughness = 0.82f, metallic = 0.12f, normalDetail = 0.92f),
            MaterialProperties(MaterialSlot.SNOW, "#A8A29E", roughness = 0.75f),
            MaterialProperties(MaterialSlot.ICE, "#78716C", roughness = 0.60f),
            MaterialProperties(MaterialSlot.WATER, "#EA580C", roughness = 0.25f, reflection = 0.65f),
            MaterialProperties(MaterialSlot.LAVA, "#FB923C", roughness = 0.30f, reflection = 0.55f),
            MaterialProperties(MaterialSlot.SOIL, "#3B2F2F", roughness = 0.92f)
        )
        PlanetStyle.FANTASY -> listOf(
            MaterialProperties(MaterialSlot.GRASS, "#2DD4BF", roughness = 0.68f, reflection = 0.22f),
            MaterialProperties(MaterialSlot.SAND, "#F0ABFC", roughness = 0.78f),
            MaterialProperties(MaterialSlot.ROCK, "#6D28D9", roughness = 0.72f, metallic = 0.15f, normalDetail = 0.82f),
            MaterialProperties(MaterialSlot.SNOW, "#FAF5FF", roughness = 0.45f, reflection = 0.45f),
            MaterialProperties(MaterialSlot.ICE, "#C084FC", roughness = 0.18f, reflection = 0.85f),
            MaterialProperties(MaterialSlot.WATER, "#4F46E5", roughness = 0.12f, reflection = 0.88f),
            MaterialProperties(MaterialSlot.LAVA, "#EC4899", roughness = 0.35f),
            MaterialProperties(MaterialSlot.SOIL, "#4C1D95", roughness = 0.84f)
        )
    }
}
