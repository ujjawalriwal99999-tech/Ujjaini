package com.example.engine.export

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.domain.model.PlacedObject
import com.example.domain.model.PlanetGenerationConfig
import com.example.domain.model.WaterConfig
import com.example.engine.assets.LocalAssetMesh
import com.example.engine.assets.LocalAssetMeshGenerator
import com.example.engine.mesh.CubeSphereTerrain
import com.example.engine.mesh.PlanetMeshBuffers
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

enum class ImageExportFormat(val extension: String, val mimeType: String, val compressFormat: Bitmap.CompressFormat) {
    PNG("png", "image/png", Bitmap.CompressFormat.PNG),
    JPEG("jpg", "image/jpeg", Bitmap.CompressFormat.JPEG)
}

object ImageExporter {
    fun saveBitmapToGallery(
        context: Context,
        bitmap: Bitmap,
        fileNamePrefix: String,
        format: ImageExportFormat,
        quality: Int = 95
    ): Result<Uri> {
        return try {
            val safeName = fileNamePrefix.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32)
            val displayName = "${safeName}_${System.currentTimeMillis()}.${format.extension}"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                    put(MediaStore.Images.Media.MIME_TYPE, format.mimeType)
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/MiniPlanet")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return Result.failure(IllegalStateException("MediaStore insert failed"))
                resolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(format.compressFormat, quality, out)
                } ?: return Result.failure(IllegalStateException("Unable to open MediaStore stream"))
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                Result.success(uri)
            } else {
                val dir = File(context.filesDir, "exports").apply { mkdirs() }
                val file = File(dir, displayName)
                FileOutputStream(file).use { out ->
                    bitmap.compress(format.compressFormat, quality, out)
                }
                Result.success(Uri.fromFile(file))
            }
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    fun writeBitmapToStream(bitmap: Bitmap, format: ImageExportFormat, out: OutputStream, quality: Int = 95) {
        bitmap.compress(format.compressFormat, quality, out)
    }
}

/**
 * Genuine Binary glTF 2.0 (.glb) Exporter.
 * Packs the sculpted planet terrain mesh, optional water sphere, and all curvature-aligned
 * 3D placed objects into standard glTF 2.0 JSON + BIN chunks.
 */
object GlbExporter {

    fun buildGlbBytes(
        planetName: String,
        terrainMesh: PlanetMeshBuffers,
        heights: FloatArray,
        resolution: Int,
        config: PlanetGenerationConfig,
        waterConfig: WaterConfig,
        objects: List<PlacedObject>
    ): ByteArray {
        val posList = ArrayList<Float>(terrainMesh.vertexCount * 3 + 4096)
        val normList = ArrayList<Float>(terrainMesh.vertexCount * 3 + 4096)
        val colList = ArrayList<Float>(terrainMesh.vertexCount * 3 + 4096)
        val idxList = ArrayList<Int>(terrainMesh.indices.size + 4096)

        val pScale = config.planetSize
        var minX = Float.POSITIVE_INFINITY; var minY = Float.POSITIVE_INFINITY; var minZ = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY; var maxY = Float.NEGATIVE_INFINITY; var maxZ = Float.NEGATIVE_INFINITY

        fun recordBounds(x: Float, y: Float, z: Float) {
            minX = min(minX, x); minY = min(minY, y); minZ = min(minZ, z)
            maxX = max(maxX, x); maxY = max(maxY, y); maxZ = max(maxZ, z)
        }

        // 1. Append terrain mesh
        val stride = PlanetMeshBuffers.FLOATS_PER_VERTEX
        for (i in 0 until terrainMesh.vertexCount) {
            val base = i * stride
            val x = terrainMesh.vertexData[base] * pScale
            val y = terrainMesh.vertexData[base + 1] * pScale
            val z = terrainMesh.vertexData[base + 2] * pScale
            posList.add(x); posList.add(y); posList.add(z)
            recordBounds(x, y, z)
            normList.add(terrainMesh.vertexData[base + 3])
            normList.add(terrainMesh.vertexData[base + 4])
            normList.add(terrainMesh.vertexData[base + 5])
            colList.add(terrainMesh.vertexData[base + 6].coerceIn(0f, 1f))
            colList.add(terrainMesh.vertexData[base + 7].coerceIn(0f, 1f))
            colList.add(terrainMesh.vertexData[base + 8].coerceIn(0f, 1f))
        }
        for (idx in terrainMesh.indices) idxList.add(idx)

        // 2. Append ocean sphere if enabled
        if (waterConfig.enabled) {
            val (wVerts, wIndices) = CubeSphereTerrain.buildWaterSphereMesh(min(resolution, 24), (1.0f + waterConfig.waterLevel) * pScale)
            val wRgb = CubeSphereTerrain.parseHexRgb(waterConfig.deepColorHex)
            val baseVertex = posList.size / 3
            for (i in 0 until wVerts.size / 6) {
                val x = wVerts[i * 6]; val y = wVerts[i * 6 + 1]; val z = wVerts[i * 6 + 2]
                posList.add(x); posList.add(y); posList.add(z)
                recordBounds(x, y, z)
                normList.add(wVerts[i * 6 + 3]); normList.add(wVerts[i * 6 + 4]); normList.add(wVerts[i * 6 + 5])
                colList.add(wRgb[0]); colList.add(wRgb[1]); colList.add(wRgb[2])
            }
            for (idx in wIndices) idxList.add(baseVertex + idx)
        }

        // 3. Append all placed 3D objects transformed to curved surface frame
        for (obj in objects) {
            val asset = LocalAssetMeshGenerator.getMesh(obj.assetType)
            val h = CubeSphereTerrain.sampleHeightAtDirection(resolution, heights, obj.nx, obj.ny, obj.nz)
            val surfaceR = (1.0f + h + obj.heightOffset) * pScale
            val s = obj.scale * pScale

            val ux = obj.nx; val uy = obj.ny; val uz = obj.nz
            val refX = if (abs(uy) < 0.9f) 0f else 1f
            val refY = if (abs(uy) < 0.9f) 1f else 0f
            var rx = refY * uz
            var ry = -refX * uz
            var rz = refX * uy - refY * ux
            val rLen = sqrt(rx * rx + ry * ry + rz * rz).coerceAtLeast(1e-5f)
            rx /= rLen; ry /= rLen; rz /= rLen
            val fx = uy * rz - uz * ry
            val fy = uz * rx - ux * rz
            val fz = ux * ry - uy * rx

            val yawRad = Math.toRadians(obj.yawDeg.toDouble()).toFloat()
            val cy = kotlin.math.cos(yawRad)
            val sy = kotlin.math.sin(yawRad)

            val baseVertex = posList.size / 3
            val aStride = LocalAssetMesh.FLOATS_PER_VERTEX
            for (v in 0 until asset.vertexCount) {
                val b = v * aStride
                val lx0 = asset.vertexData[b] * s
                val ly0 = asset.vertexData[b + 1] * s
                val lz0 = asset.vertexData[b + 2] * s
                val lx = lx0 * cy + lz0 * sy
                val lz = -lx0 * sy + lz0 * cy

                val wx = ux * surfaceR + rx * lx + ux * ly0 + fx * lz
                val wy = uy * surfaceR + ry * lx + uy * ly0 + fy * lz
                val wz = uz * surfaceR + rz * lx + uz * ly0 + fz * lz
                posList.add(wx); posList.add(wy); posList.add(wz)
                recordBounds(wx, wy, wz)

                val lnx0 = asset.vertexData[b + 3]
                val lny0 = asset.vertexData[b + 4]
                val lnz0 = asset.vertexData[b + 5]
                val lnx = lnx0 * cy + lnz0 * sy
                val lnz = -lnx0 * sy + lnz0 * cy
                normList.add(rx * lnx + ux * lny0 + fx * lnz)
                normList.add(ry * lnx + uy * lny0 + fy * lnz)
                normList.add(rz * lnx + uz * lny0 + fz * lnz)

                colList.add(asset.vertexData[b + 6].coerceIn(0f, 1f))
                colList.add(asset.vertexData[b + 7].coerceIn(0f, 1f))
                colList.add(asset.vertexData[b + 8].coerceIn(0f, 1f))
                idxList.add(baseVertex + v)
            }
        }

        val vertexCount = posList.size / 3
        val indexCount = idxList.size

        val posBytes = vertexCount * 12
        val normBytes = vertexCount * 12
        val colBytes = vertexCount * 12
        val idxBytes = indexCount * 4
        val rawBinLength = posBytes + normBytes + colBytes + idxBytes
        val paddedBinLength = (rawBinLength + 3) and 3.inv()

        val binBuf = ByteBuffer.allocate(paddedBinLength).order(ByteOrder.LITTLE_ENDIAN)
        for (f in posList) binBuf.putFloat(f)
        for (f in normList) binBuf.putFloat(f)
        for (f in colList) binBuf.putFloat(f)
        for (i in idxList) binBuf.putInt(i)
        while (binBuf.position() < paddedBinLength) binBuf.put(0.toByte())

        val safeName = planetName.replace("\"", "'")
        val json = """
        {
          "asset":{"version":"2.0","generator":"MiniPlanet Offline 3D Studio"},
          "scene":0,
          "scenes":[{"name":"$safeName","nodes":[0]}],
          "nodes":[{"mesh":0,"name":"$safeName"}],
          "meshes":[{"name":"PlanetWorld","primitives":[{"attributes":{"POSITION":0,"NORMAL":1,"COLOR_0":2},"indices":3}]}],
          "buffers":[{"byteLength":$paddedBinLength}],
          "bufferViews":[
            {"buffer":0,"byteOffset":0,"byteLength":$posBytes,"target":34962},
            {"buffer":0,"byteOffset":$posBytes,"byteLength":$normBytes,"target":34962},
            {"buffer":0,"byteOffset":${posBytes + normBytes},"byteLength":$colBytes,"target":34962},
            {"buffer":0,"byteOffset":${posBytes + normBytes + colBytes},"byteLength":$idxBytes,"target":34963}
          ],
          "accessors":[
            {"bufferView":0,"componentType":5126,"count":$vertexCount,"type":"VEC3","min":[$minX,$minY,$minZ],"max":[$maxX,$maxY,$maxZ]},
            {"bufferView":1,"componentType":5126,"count":$vertexCount,"type":"VEC3"},
            {"bufferView":2,"componentType":5126,"count":$vertexCount,"type":"VEC3"},
            {"bufferView":3,"componentType":5125,"count":$indexCount,"type":"SCALAR"}
          ]
        }
        """.trimIndent().replace("\n", "")

        val jsonBytesRaw = json.toByteArray(Charsets.UTF_8)
        val paddedJsonLength = (jsonBytesRaw.size + 3) and 3.inv()
        val totalLength = 12 + 8 + paddedJsonLength + 8 + paddedBinLength

        val out = ByteArrayOutputStream(totalLength)
        val header = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
        header.putInt(0x46546C67) // "glTF"
        header.putInt(2)          // version 2
        header.putInt(totalLength)
        out.write(header.array())

        // JSON chunk
        val jsonChunkHeader = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
        jsonChunkHeader.putInt(paddedJsonLength)
        jsonChunkHeader.putInt(0x4E4F534A) // "JSON"
        out.write(jsonChunkHeader.array())
        out.write(jsonBytesRaw)
        repeat(paddedJsonLength - jsonBytesRaw.size) { out.write(' '.code) }

        // BIN chunk
        val binChunkHeader = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
        binChunkHeader.putInt(paddedBinLength)
        binChunkHeader.putInt(0x004E4942) // "BIN\0"
        out.write(binChunkHeader.array())
        out.write(binBuf.array())

        return out.toByteArray()
    }
}
