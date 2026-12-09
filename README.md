# Mini Planet — Offline 3D World Creation Studio

Mini Planet is a 100% offline Android 3D world creation application built with **Kotlin**, **Jetpack Compose**, **OpenGL ES 3.0**, **Room**, and **DataStore**. Users can procedurally generate miniature spherical worlds, sculpt terrain directly on the 3D globe, configure animated spherical oceans, place curvature-aligned vegetation and cities, simulate weather and day/night lighting, and export renders (`PNG`/`JPEG`), `glTF 2.0 (.glb)` 3D models, and `.miniplanet` project backups without internet connectivity.

## Core Architecture

- **`domain/model/PlanetModels.kt`**: World configuration models (`PlanetGenerationConfig`, `WaterConfig`, `WeatherConfig`, `LightingConfig`, `MaterialProperties`, `PlacedObject`, `PlanetWorldSnapshot`).
- **`engine/noise/ProceduralNoise3D.kt`**: Deterministic seeded 3D FBM, ridged multifractal, domain-warped, and crater noise evaluated directly on 3D unit sphere coordinates.
- **`engine/mesh/CubeSphereTerrain.kt`**: Seamless 6-face spherified cube-sphere terrain generator, seam stitching table, real-time 3D raycast picking, and 9 sculpting brushes (`Raise`, `Lower`, `Smooth`, `Flatten`, `Mountain`, `Valley`, `Island`, `Erosion`, `River`).
- **`engine/assets/LocalAssetMeshGenerator.kt`**: Local procedural 3D mesh library (18 vegetation & building assets) with surface normal alignment and emissive night-window channels.
- **`engine/render/PlanetGlRenderer.kt` & `ShaderPrograms.kt`**: OpenGL ES 3.0 (`#version 300 es`) pipeline rendering displaced terrain, triplanar micro-detail, live brush ring cursor, animated concentric ocean sphere, Fresnel atmosphere rim, planetary rings, starfield, 3D clouds, and GPU weather particles.
- **`data/local/` & `data/repository/PlanetRepository.kt`**: Room project metadata, DataStore studio preferences, atomic JSON + binary float heightmap persistence, autosave crash recovery, and ZIP `.miniplanet` archive import/export.
- **`engine/export/GlbExporter.kt`**: Binary glTF 2.0 (`.glb`) exporter and MediaStore `PNG`/`JPEG` gallery exporter.

## Rendering & Simulation Notes / Limitations

- **100% Offline**: No network permissions, cloud backends, or external APIs are used.
- **Visual Weather Simulation**: Rain, snow, clouds, wind drift, and storm lightning are real-time GPU particle & shader simulations designed for interactive visual storytelling rather than scientific meteorological prediction.
- **Lighting & Shadows**: Uses horizon-terminator planetary shadowing and surface-normal dot shading for smooth 60 FPS mobile performance without multi-pass shadow map overhead.
- **Mobile LOD**: Low (`24x24` per cube face), Medium (`36x36`), and High (`50x50`) quality modes adapt triangle count and particle budgets to device memory.

## Building & Testing

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```
